/*
 * Writes shared/.../ui/kit/Icons.kt from the Phosphor icons (MIT, licenses/Phosphor-MIT.txt).
 * The icons keep the names the screens use. To add one, add a line here and run:
 *   npm install --prefix /tmp/icons @phosphor-icons/core && node tools/icons.mjs /tmp/icons/node_modules/@phosphor-icons/core/assets
 */
import fs from 'node:fs'
import path from 'node:path'

const from = process.argv[2]
const root = path.join(import.meta.dirname, '..')
// Name in the app: name in Phosphor. Small signs are bold lines, things are filled.
const bold = {
  Add: 'plus', Check: 'check', ChevronLeft: 'caret-left', ChevronRight: 'caret-right', Close: 'x', ExpandMore: 'caret-down', KeyboardArrowDown: 'caret-down', KeyboardArrowUp: 'caret-up',
  MoreVert: 'dots-three-vertical', Search: 'magnifying-glass', Menu: 'list', Tune: 'sliders-horizontal', FilterList: 'funnel-simple', Refresh: 'arrows-clockwise', Sync: 'arrows-clockwise', DoneAll: 'checks',
  Link: 'link', LinkOff: 'link-break', History: 'clock-counter-clockwise', MergeType: 'arrows-merge', StarBorder: 'star', ShortText: 'text-align-left', Insights: 'chart-line-up', CenterFocusStrong: 'crosshair', DocumentScanner: 'scan',
  RadioButtonUnchecked: 'circle', SaveAlt: 'download-simple', UploadFile: 'upload-simple', AccountTree: 'tree-structure',
}
const fill = {
  AccountCircle: 'user-circle', AddAPhoto: 'camera-plus', Alarm: 'bell', AutoAwesome: 'sparkle', BeachAccess: 'umbrella', Cake: 'cake', CalendarMonth: 'calendar-blank', Call: 'phone', CardGiftcard: 'gift',
  Celebration: 'confetti', CheckCircle: 'check-circle', ChildCare: 'baby', Church: 'church', CleaningServices: 'broom', CloudDone: 'cloud-check', CloudOff: 'cloud-slash', Computer: 'desktop', Contacts: 'address-book',
  ContentCopy: 'copy', Delete: 'trash', DeleteForever: 'trash', DirectionsCar: 'car', Edit: 'pencil-simple', EditNote: 'note-pencil', Elderly: 'person-simple-walk', Email: 'envelope-simple', Event: 'calendar-check',
  FamilyRestroom: 'users-four', Favorite: 'heart', FitnessCenter: 'barbell', Flight: 'airplane', Groups: 'users-three', Handshake: 'handshake', Hiking: 'person-simple-hike', HolidayVillage: 'house-line', Home: 'house', Image: 'image',
  Info: 'info', Label: 'tag', Lightbulb: 'lightbulb', LocalCafe: 'coffee', LocalHospital: 'first-aid-kit', LocationCity: 'buildings', Lock: 'lock', Mosque: 'mosque', Movie: 'film-slate', MusicNote: 'music-note', Notifications: 'bell',
  Palette: 'palette', Park: 'tree', People: 'users-three', Person: 'user', PersonAdd: 'user-plus', Payments: 'hand-coins', PersonSearch: 'user-list', Pets: 'paw-print', Phone: 'phone', PhotoCamera: 'camera', PhotoLibrary: 'images', PictureAsPdf: 'file-pdf',
  Pool: 'swimming-pool', Restaurant: 'fork-knife', Save: 'floppy-disk', Savings: 'piggy-bank', Schedule: 'clock', School: 'graduation-cap', SportsCricket: 'cricket', SportsEsports: 'game-controller', SportsSoccer: 'soccer-ball',
  Star: 'star', Storefront: 'storefront', SupervisorAccount: 'chalkboard-teacher', SupportAgent: 'headset', TempleHindu: 'bank', Train: 'train', Videocam: 'video-camera', VolunteerActivism: 'hand-heart', WbSunny: 'sun-horizon',
  Work: 'briefcase', Workspaces: 'circles-three',
}
// These turn round where people read from right to left.
const mirroredBold = { ArrowBack: 'arrow-left', KeyboardArrowRight: 'caret-right', List: 'list-bullets', OpenInNew: 'arrow-square-out' }
const mirroredFill = { Chat: 'chat-circle', DirectionsBike: 'bicycle', HelpOutline: 'question', MenuBook: 'book-open', PhoneMissed: 'phone-x' }
const plain = { CalendarMonth: 'calendar-blank', Menu: 'list', People: 'users-three', WbSunny: 'sun-horizon' }

const line = (weight, flip) => ([name, file]) => {
  const svg = fs.readFileSync(path.join(from, weight, `${file}-${weight}.svg`), 'utf8')
  const d = [...svg.matchAll(/<path d="([^"]+)"/g)].map(m => m[1]).join('')
  if (!d || /<(circle|rect|line|poly)/.test(svg)) throw new Error(file)
  return `val ${name} by icon(${flip}, "${d}")`
}
const part = (...lists) => lists.flat().join('\n')
const out = `package io.github.vedarathna.sociallink.ui.kit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Written by tools/icons.mjs from the Phosphor icons. Do not change it by hand.

private fun icon(flip: Boolean, path: String) = lazy(LazyThreadSafetyMode.PUBLICATION) {
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 256f, viewportHeight = 256f, autoMirror = flip).addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()
}

/** Every icon of the app. */
object Icons {
    object Rounded {
${part(Object.entries(bold).map(line('bold', false)), Object.entries(fill).map(line('fill', false))).replace(/^/gm, '        ')}
    }
    /** The tabs that are not chosen. */
    object Outlined {
${part(Object.entries(plain).map(line('bold', false))).replace(/^/gm, '        ')}
    }
    object AutoMirrored {
        object Rounded {
${part(Object.entries(mirroredBold).map(line('bold', true)), Object.entries(mirroredFill).map(line('fill', true))).replace(/^/gm, '            ')}
        }
    }
}
`
fs.writeFileSync(path.join(root, 'shared/src/commonMain/kotlin/io/github/vedarathna/sociallink/ui/kit/Icons.kt'), out)
