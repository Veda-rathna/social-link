import Foundation

/// The folder the app, its widget and its share button have in common. The Kotlin twin is AppGroup in SharedIn.kt; both must pick the same group.
/// Tools that sign the app for another Apple account rename the group, so the profile they put into the app tells its new name.
enum AppGroup {
    static let id = Bundle.main.object(forInfoDictionaryKey: "SocialLinkGroup") as? String ?? "group.io.github.vedarathna.sociallink"

    /// Nil when the app was signed without any group.
    static var folder: URL? {
        // A signing tool may give an extension the app's group but not say so in the extension, so the app around it is asked as well.
        let own = Bundle.main.bundleURL
        let bundles = own.pathExtension == "appex" ? [own, own.deletingLastPathComponent().deletingLastPathComponent()] : [own]
        let granted = bundles.flatMap { groups(try? Data(contentsOf: $0.appendingPathComponent("embedded.mobileprovision"))) }
        for name in [id] + Set(granted).sorted() where !name.contains("*") {
            if let folder = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: name) { return folder }
        }
        return nil
    }

    /// The profile is a signed envelope around a property list.
    private static func groups(_ profile: Data?) -> [String] {
        guard let profile, let start = profile.range(of: Data("<?xml".utf8)),
              let end = profile.range(of: Data("</plist>".utf8), in: start.lowerBound..<profile.endIndex),
              let list = try? PropertyListSerialization.propertyList(from: profile[start.lowerBound..<end.upperBound], format: nil) as? [String: Any],
              let rights = list["Entitlements"] as? [String: Any] else { return [] }
        return rights["com.apple.security.application-groups"] as? [String] ?? []
    }
}
