@file:OptIn(ExperimentalForeignApi::class)

package io.github.vedarathna.sociallink.ios

import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSThread
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIPresentationController
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.presentationController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Completion handlers arrive on any queue, and UIKit allows only the main one. */
internal fun onMain(block: () -> Unit) {
    if (NSThread.isMainThread) block() else dispatch_async(dispatch_get_main_queue()) { block() }
}

/** The controller that a new sheet has to be presented from. An app with scenes has no single key window. Main thread only. */
internal fun topController(): UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    val scene = scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive } ?: scenes.firstOrNull() ?: return null
    val windows = scene.windows.filterIsInstance<UIWindow>()
    var top = (windows.firstOrNull { it.keyWindow } ?: windows.firstOrNull())?.rootViewController ?: return null
    while (true) top = top.presentedViewController?.takeIf { !it.beingDismissed } ?: return top
}

/** UIKit holds its delegates weakly, so they are kept here until the sheet is finished. */
private val alive = mutableSetOf<Any>()

/** A system sheet and the object that hears its answer. */
internal class Shown(val controller: UIViewController, val delegate: NSObject)

private class Swiped(val closed: () -> Unit) : NSObject(), UIAdaptivePresentationControllerDelegateProtocol {
    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) = closed()
}

/**
 * Presents a system sheet and waits for its one answer. The first call of `finish` counts and closes the sheet.
 * [dismissed] is the answer when the user swipes it away, or when there is nothing to present from.
 */
internal suspend fun <T> present(dismissed: T, build: (finish: (T) -> Unit) -> Shown): T = withContext(Dispatchers.Main) {
    val top = topController() ?: return@withContext dismissed
    suspendCancellableCoroutine { c ->
        var done = false
        var held: List<Any> = emptyList()
        var sheet: UIViewController? = null
        fun close(then: () -> Unit) {
            done = true
            alive.removeAll(held.toSet())
            // Asked of the presenter, so that anything the sheet itself has opened (a search) goes too.
            val presenter = sheet?.takeIf { !it.beingDismissed }?.presentingViewController
            if (presenter != null) presenter.dismissViewControllerAnimated(true) { then() } else then()
        }
        val finish: (T) -> Unit = { value -> onMain { if (!done) close { if (c.isActive) c.resume(value) } } }
        val shown = build(finish)
        val swiped = Swiped { finish(dismissed) }
        sheet = shown.controller
        held = listOf(shown.delegate, swiped)
        alive.addAll(held)
        shown.controller.presentationController?.delegate = swiped
        c.invokeOnCancellation { onMain { if (!done) close {} } }
        top.presentViewController(shown.controller, animated = true, completion = null)
    }
}
