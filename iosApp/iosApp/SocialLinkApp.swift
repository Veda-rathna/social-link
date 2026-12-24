import UIKit
import WidgetKit
import SocialLinkShared

// Every call into the Kotlin app is in this file.

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    private var widgetObserver: NSObjectProtocol?

    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        // WidgetKit has no Objective-C side, so Kotlin asks for a redraw with this notification.
        widgetObserver = NotificationCenter.default.addObserver(forName: Notification.Name("io.github.vedarathna.sociallink.widgetChanged"), object: nil, queue: .main) { _ in
            WidgetCenter.shared.reloadAllTimelines()
        }
        // Background tasks and the notification delegate must be registered before this returns.
        IosApp.shared.start()
        return true
    }

    func application(_ application: UIApplication, configurationForConnecting connectingSceneSession: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        configuration.delegateClass = SceneDelegate.self
        return configuration
    }
}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: windowScene)
        // As the root it fills the screen; Compose handles the safe areas and the keyboard itself.
        window.rootViewController = IosApp.shared.viewController()
        window.makeKeyAndVisible()
        self.window = window
        // What started the app: a widget tap, a link or an item of the icon's menu.
        connectionOptions.urlContexts.forEach { IosApp.shared.open(url: $0.url.absoluteString) }
        if let item = connectionOptions.shortcutItem { IosApp.shared.quickAction(type: item.type) }
    }

    func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
        URLContexts.forEach { IosApp.shared.open(url: $0.url.absoluteString) }
    }

    func windowScene(_ windowScene: UIWindowScene, performActionFor shortcutItem: UIApplicationShortcutItem, completionHandler: @escaping (Bool) -> Void) {
        IosApp.shared.quickAction(type: shortcutItem.type)
        completionHandler(true)
    }

    func sceneDidBecomeActive(_ scene: UIScene) {
        IosApp.shared.becameActive()
    }

    func sceneDidEnterBackground(_ scene: UIScene) {
        IosApp.shared.enteredBackground()
        WidgetCenter.shared.reloadAllTimelines()
    }
}
