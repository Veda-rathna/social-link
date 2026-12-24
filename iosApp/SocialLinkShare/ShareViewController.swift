import ImageIO
import UIKit
import UniformTypeIdentifiers

// Leaves what was shared in the app group, folder "shared", for the app to pick up:
// shared.json {"text":"...","image":"<file name in the same folder>","vcard":"<the card's text>"}, one of the three set.
// An extension may not open its app, so it asks the person to do that.

@objc(ShareViewController)
final class ShareViewController: UIViewController {
    private let message = UILabel()
    private let done = UIButton(configuration: .filled())

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground

        message.font = .preferredFont(forTextStyle: .headline)
        message.adjustsFontForContentSizeCategory = true
        message.numberOfLines = 0
        message.textAlignment = .center
        message.text = "Please wait…"
        done.configuration?.title = "Done"
        done.isEnabled = false
        done.addAction(UIAction { [weak self] _ in self?.extensionContext?.completeRequest(returningItems: nil) }, for: .touchUpInside)

        let stack = UIStackView(arrangedSubviews: [message, done])
        stack.axis = .vertical
        stack.spacing = 24
        stack.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(stack)
        NSLayoutConstraint.activate([
            stack.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            stack.leadingAnchor.constraint(equalTo: view.layoutMarginsGuide.leadingAnchor),
            stack.trailingAnchor.constraint(equalTo: view.layoutMarginsGuide.trailingAnchor),
        ])

        Task { @MainActor in
            guard AppGroup.folder != nil else {
                message.text = "Sharing into Social Link does not work, because the app was signed without its app group."
                done.isEnabled = true
                return
            }
            let saved = await save()
            message.text = saved ? "Saved. Open Social Link to finish." : "That could not be read."
            done.isEnabled = true
        }
    }

    /// A picture comes first, then a contact, then text, as on Android.
    private func save() async -> Bool {
        let items = (extensionContext?.inputItems as? [NSExtensionItem]) ?? []
        let providers = items.flatMap { $0.attachments ?? [] }
        guard let group = AppGroup.folder else { return false }
        let folder = group.appendingPathComponent("shared", isDirectory: true)
        // Only the latest share waits for the app.
        try? FileManager.default.removeItem(at: folder)
        guard (try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)) != nil else { return false }

        var content = ["text": "", "image": "", "vcard": ""]
        if let picture = providers.first(where: { $0.hasItemConformingToTypeIdentifier(UTType.image.identifier) }) {
            let name = UUID().uuidString + ".jpg"
            guard await copyPicture(picture, to: folder.appendingPathComponent(name)) else { return false }
            content["image"] = name
        } else if let card = providers.first(where: { $0.hasItemConformingToTypeIdentifier(UTType.vCard.identifier) }) {
            guard let data = await data(card, type: .vCard), data.count <= 2_000_000,
                  let text = String(data: data, encoding: .utf8) ?? String(data: data, encoding: .isoLatin1) else { return false }
            content["vcard"] = text
        } else {
            var parts: [String] = []
            for item in items { parts += [item.attributedTitle?.string, item.attributedContentText?.string].compactMap { $0 } }
            for provider in providers {
                if provider.hasItemConformingToTypeIdentifier(UTType.url.identifier) {
                    if let url = await url(provider), !url.isFileURL { parts.append(url.absoluteString) }
                } else if provider.hasItemConformingToTypeIdentifier(UTType.plainText.identifier) {
                    if let text = await string(provider) { parts.append(text) }
                }
            }
            var seen = Set<String>()
            let text = parts.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty && seen.insert($0).inserted }.joined(separator: "\n")
            if text.isEmpty { return false }
            content["text"] = String(text.prefix(2000))
        }
        guard let json = try? JSONSerialization.data(withJSONObject: content) else { return false }
        return (try? json.write(to: folder.appendingPathComponent("shared.json"), options: .atomic)) != nil
    }

    /// Scales down while reading, so a large photo never sits whole in the little memory an extension has.
    private func copyPicture(_ provider: NSItemProvider, to target: URL) async -> Bool {
        await withCheckedContinuation { continuation in
            // The file is only there until this handler returns.
            _ = provider.loadFileRepresentation(forTypeIdentifier: UTType.image.identifier) { url, _ in
                let options: [CFString: Any] = [
                    kCGImageSourceCreateThumbnailFromImageAlways: true,
                    kCGImageSourceCreateThumbnailWithTransform: true,
                    kCGImageSourceThumbnailMaxPixelSize: 2000,
                ]
                guard let url,
                      let source = CGImageSourceCreateWithURL(url as CFURL, [kCGImageSourceShouldCache: false] as CFDictionary),
                      let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary),
                      let destination = CGImageDestinationCreateWithURL(target as CFURL, UTType.jpeg.identifier as CFString, 1, nil)
                else { return continuation.resume(returning: false) }
                CGImageDestinationAddImage(destination, image, [kCGImageDestinationLossyCompressionQuality: 0.9] as CFDictionary)
                continuation.resume(returning: CGImageDestinationFinalize(destination))
            }
        }
    }

    private func data(_ provider: NSItemProvider, type: UTType) async -> Data? {
        await withCheckedContinuation { continuation in
            _ = provider.loadDataRepresentation(forTypeIdentifier: type.identifier) { data, _ in continuation.resume(returning: data) }
        }
    }

    private func url(_ provider: NSItemProvider) async -> URL? {
        await withCheckedContinuation { continuation in
            _ = provider.loadObject(ofClass: URL.self) { url, _ in continuation.resume(returning: url) }
        }
    }

    private func string(_ provider: NSItemProvider) async -> String? {
        await withCheckedContinuation { continuation in
            _ = provider.loadObject(ofClass: String.self) { text, _ in continuation.resume(returning: text) }
        }
    }
}
