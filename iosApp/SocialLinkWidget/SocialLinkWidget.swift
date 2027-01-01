import SwiftUI
import WidgetKit

// The app writes "widget.json" into the app group; the widget only reads it.
// {"days":[{"date":"yyyy-MM-dd","title":"...","lines":[{"text":"...","detail":"...","target":"person/<id>","late":false}],"more":0}],"empty":"..."}
// days: today and the coming days, so the widget turns over at midnight by itself.
// title: the summary beside the date; on a day without lines it is the line under "empty", such as the next date.
// empty: the headline of a day without lines; with no days at all, the whole message. late (optional): time to call.

struct Line: Decodable {
    var text = "", detail = "", target = "today"
    var late = false

    enum Key: String, CodingKey { case text, detail, target, late }

    init(text: String, detail: String) { self.text = text; self.detail = detail }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: Key.self)
        text = (try? c.decode(String.self, forKey: .text)) ?? ""
        detail = (try? c.decode(String.self, forKey: .detail)) ?? ""
        target = (try? c.decode(String.self, forKey: .target)) ?? "today"
        late = (try? c.decode(Bool.self, forKey: .late)) ?? false
    }
}

struct Day: Decodable {
    var date = "", title = ""
    var lines: [Line] = []
    var more = 0

    enum Key: String, CodingKey { case date, title, lines, more }

    init(title: String, lines: [Line]) { self.title = title; self.lines = lines }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: Key.self)
        date = (try? c.decode(String.self, forKey: .date)) ?? ""
        title = (try? c.decode(String.self, forKey: .title)) ?? ""
        lines = (try? c.decode([Line].self, forKey: .lines)) ?? []
        more = (try? c.decode(Int.self, forKey: .more)) ?? 0
    }
}

struct WidgetFile: Decodable {
    var days: [Day] = []
    var empty = ""

    enum Key: String, CodingKey { case days, empty }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: Key.self)
        days = (try? c.decode([Day].self, forKey: .days)) ?? []
        empty = (try? c.decode(String.self, forKey: .empty)) ?? ""
    }

    static func load() -> WidgetFile? {
        guard let folder = AppGroup.folder,
              let data = try? Data(contentsOf: folder.appendingPathComponent("widget.json")) else { return nil }
        return try? JSONDecoder().decode(WidgetFile.self, from: data)
    }
}

struct DueEntry: TimelineEntry {
    let date: Date
    /// Nil when there is nothing to list, and `message` says why.
    var day: Day?
    var message = ""
    var detail = ""
}

struct Provider: TimelineProvider {
    private static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        return calendar
    }

    private static func key(_ date: Date) -> String {
        let c = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", c.year ?? 0, c.month ?? 0, c.day ?? 0)
    }

    private static func entry(_ file: WidgetFile?, at date: Date) -> DueEntry {
        guard let file, !file.days.isEmpty else {
            let empty = file?.empty ?? ""
            return DueEntry(date: date, message: !empty.isEmpty ? empty : AppGroup.folder == nil ? "Signed without its app group" : "Open the app to start")
        }
        let today = key(date)
        if let day = file.days.first(where: { $0.date == today }), !day.lines.isEmpty {
            return DueEntry(date: date, day: day)
        }
        // Past the last day written, the widget no longer knows what is due.
        if today > (file.days.map(\.date).max() ?? "") { return DueEntry(date: date, message: "Open Social Link to update") }
        let detail = file.days.first(where: { $0.date == today })?.title ?? ""
        return DueEntry(date: date, message: file.empty.isEmpty ? "Nothing to do today" : file.empty, detail: detail)
    }

    func placeholder(in context: Context) -> DueEntry {
        DueEntry(date: Date(), day: Day(title: "1 person to call", lines: [Line(text: "Name", detail: "Last talked 30 days ago")]))
    }

    func getSnapshot(in context: Context, completion: @escaping (DueEntry) -> Void) {
        completion(context.isPreview && WidgetFile.load() == nil ? placeholder(in: context) : Self.entry(WidgetFile.load(), at: Date()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<DueEntry>) -> Void) {
        let file = WidgetFile.load()
        let now = Date()
        let start = Self.calendar.startOfDay(for: now)
        var entries = [Self.entry(file, at: now)]
        let last = file?.days.map(\.date).max() ?? ""
        // One entry per midnight, up to the first day that is no longer covered.
        for offset in 1...60 {
            guard let midnight = Self.calendar.date(byAdding: .day, value: offset, to: start) else { break }
            entries.append(Self.entry(file, at: midnight))
            if Self.key(midnight) > last { break }
        }
        completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(4 * 60 * 60))))
    }
}

private extension Color {
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { traits in
            let v = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor(red: CGFloat((v >> 16) & 0xFF) / 255, green: CGFloat((v >> 8) & 0xFF) / 255, blue: CGFloat(v & 0xFF) / 255, alpha: 1)
        })
    }

    // The default look of the app's theme.
    static let card = Color(light: 0xFFFFFF, dark: 0x211D3D)
    static let ink = Color(light: 0x1B1733, dark: 0xF4F2FF)
    static let soft = Color(light: 0x5B5675, dark: 0xB8B2D8)
    static let lateBar = Color(light: 0xFFB9AF, dark: 0x7C342C)
    static let lateInk = Color(light: 0x7A1D14, dark: 0xFFD5CF)
}

private func link(_ target: String) -> URL {
    let path = target.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed) ?? "today"
    let scheme = Bundle.main.object(forInfoDictionaryKey: "SocialLinkScheme") as? String ?? "sociallink"
    return URL(string: "\(scheme)://open/\(path)") ?? URL(string: "sociallink://open/today")!
}

struct TodayView: View {
    @Environment(\.widgetFamily) private var family
    let entry: DueEntry

    private var lines: [Line] { entry.day?.lines ?? [] }
    private var total: Int { lines.count + (entry.day?.more ?? 0) }

    var body: some View {
        content
            // A small or lock screen widget is one tap target.
            .widgetURL(link(lines.count == 1 ? lines[0].target : "today"))
            .containerBackground(for: .widget) { Color.card }
    }

    @ViewBuilder private var content: some View {
        switch family {
        case .accessoryInline:
            Text(lines.first?.text ?? entry.message).privacySensitive()
        case .accessoryCircular:
            ZStack {
                AccessoryWidgetBackground()
                if entry.day != nil { Text("\(total)").font(.title2.bold()) }
                else { Image(systemName: "person.2.fill") }
            }
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 1) {
                if let first = lines.first {
                    Text(first.text).font(.headline).lineLimit(1).privacySensitive()
                    Text(first.detail).font(.caption).lineLimit(1).privacySensitive()
                    if total > 1 { Text("\(total - 1) more").font(.caption2) }
                } else {
                    Text(entry.message).font(.headline).lineLimit(2)
                    if !entry.detail.isEmpty { Text(entry.detail).font(.caption).lineLimit(1).privacySensitive() }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        default:
            home
        }
    }

    private var home: some View {
        let shown = Array(lines.prefix(family == .systemSmall ? 2 : 3))
        let hidden = total - shown.count
        return VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                Text(entry.date, format: .dateTime.weekday(.abbreviated).day()).font(.system(size: 16, weight: .bold)).foregroundStyle(Color.ink)
                if family != .systemSmall, let title = entry.day?.title {
                    Text(title).font(.system(size: 13)).foregroundStyle(Color.soft)
                }
            }
            .lineLimit(1)
            if shown.isEmpty {
                Text(entry.message).font(.system(size: 15, weight: .medium)).foregroundStyle(Color.ink).lineLimit(2).padding(.top, 8)
                if !entry.detail.isEmpty { Text(entry.detail).font(.system(size: 13)).foregroundStyle(Color.soft).lineLimit(3) }
            }
            ForEach(shown.indices, id: \.self) { i in
                // Links only work from medium up; a small widget uses widgetURL above.
                Link(destination: link(shown[i].target)) { row(shown[i]) }
            }
            if hidden > 0 { Text("\(hidden) more").font(.system(size: 12)).foregroundStyle(Color.soft) }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private func row(_ line: Line) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(line.text).font(.system(size: 14, weight: .medium)).foregroundStyle(Color.ink)
            Text(line.detail).font(.system(size: 12)).foregroundStyle(line.late ? Color.lateInk : Color.soft)
        }
        .lineLimit(1)
        .padding(.horizontal, line.late ? 8 : 0)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(line.late ? Color.lateBar : Color.clear, in: RoundedRectangle(cornerRadius: 10))
    }
}

@main
struct SocialLinkWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "today", provider: Provider()) { TodayView(entry: $0) }
            .configurationDisplayName("Today")
            .description("What is due today")
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular, .accessoryCircular, .accessoryInline])
    }
}
