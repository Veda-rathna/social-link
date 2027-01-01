package io.github.vedarathna.sociallink.rules

/** How a message sounds, and its language. The keys are kept in the settings of the device. */
enum class Tone(val key: String) { WARM("warm"), PLAYFUL("playful"), FORMAL("formal") }
enum class Tongue(val key: String, /** In its own script, as the person who reads it would look for it. */ val label: String) { ENGLISH("en", "English"), HINDI("hi", "हिन्दी"), TAMIL("ta", "தமிழ்") }

/** The languages a person can choose. The Hindi and Tamil texts below wait for a check by a native speaker; name them here to offer them. */
val TONGUES = listOf(Tongue.ENGLISH)

/** What a message is for, from the key of a date. An empty key = just saying hello. */
private fun occasion(dateKey: String) = when (dateKey) { "bday" -> 0; "anniv" -> 1; "" -> 3; else -> 2 }

// %s is the name. In the order birthday, anniversary, another day, hello.
private val texts: Map<Pair<Tongue, Tone>, List<String>> = mapOf(
    (Tongue.ENGLISH to Tone.WARM) to listOf("Happy birthday, %s! I hope the year ahead is a good one for you.", "Happy anniversary, %s! Wishing you both many more happy years.", "Thinking of you today, %s.", "Hi %s, it has been a while. How have you been?"),
    (Tongue.ENGLISH to Tone.PLAYFUL) to listOf("Happy birthday, %s! Save me a slice of cake 🎂", "Happy anniversary, %s! Still going strong 🎉", "Big day today, %s! Thinking of you 🎉", "Hey %s! Are you hiding from me? Tell me everything 😄"),
    (Tongue.ENGLISH to Tone.FORMAL) to listOf("Dear %s, many happy returns of the day. I wish you good health and success.", "Dear %s, congratulations on your anniversary. My best wishes to you both.", "Dear %s, my best wishes to you today.", "Dear %s, I hope you are well. I would be glad to catch up when you have time."),
    (Tongue.HINDI to Tone.WARM) to listOf("जन्मदिन मुबारक हो, %s! आने वाला साल आपके लिए खुशियों से भरा हो।", "शादी की सालगिरह मुबारक हो, %s! आप दोनों हमेशा खुश रहें।", "आज आपकी याद आ रही है, %s।", "नमस्ते %s, बहुत दिन हो गए। आप कैसे हैं?"),
    (Tongue.HINDI to Tone.PLAYFUL) to listOf("जन्मदिन मुबारक, %s! मेरे लिए केक बचाकर रखना 🎂", "सालगिरह मुबारक, %s! पार्टी कब है? 🎉", "आज का दिन खास है, %s! 🎉", "अरे %s! कहाँ गायब हो? सब हाल सुनाओ 😄"),
    (Tongue.HINDI to Tone.FORMAL) to listOf("आदरणीय %s, जन्मदिन की हार्दिक शुभकामनाएँ। आपके अच्छे स्वास्थ्य और सफलता की कामना है।", "आदरणीय %s, विवाह वर्षगाँठ की हार्दिक शुभकामनाएँ।", "आदरणीय %s, आज के दिन की हार्दिक शुभकामनाएँ।", "आदरणीय %s, आशा है आप कुशल होंगे। समय मिलने पर बात करके खुशी होगी।"),
    (Tongue.TAMIL to Tone.WARM) to listOf("இனிய பிறந்தநாள் வாழ்த்துகள், %s! இந்த ஆண்டு மகிழ்ச்சியாக அமையட்டும்.", "இனிய திருமண நாள் வாழ்த்துகள், %s! இருவரும் என்றும் மகிழ்ச்சியாக இருங்கள்.", "இன்று உங்களை நினைத்துக்கொண்டேன், %s.", "வணக்கம் %s, பேசி நாளாகிவிட்டது. எப்படி இருக்கிறீர்கள்?"),
    (Tongue.TAMIL to Tone.PLAYFUL) to listOf("பிறந்தநாள் வாழ்த்துகள், %s! எனக்கும் ஒரு துண்டு கேக் 🎂", "திருமண நாள் வாழ்த்துகள், %s! ட்ரீட் எப்போது? 🎉", "இன்று சிறப்பான நாள், %s! 🎉", "ஹாய் %s! ஆளையே காணோமே? என்ன விசேஷம் 😄"),
    (Tongue.TAMIL to Tone.FORMAL) to listOf("மதிப்பிற்குரிய %s, இனிய பிறந்தநாள் நல்வாழ்த்துகள். நல்ல ஆரோக்கியமும் வெற்றியும் பெற வாழ்த்துகிறேன்.", "மதிப்பிற்குரிய %s, இனிய திருமண நாள் நல்வாழ்த்துகள்.", "மதிப்பிற்குரிய %s, இன்றைய நாளுக்கு என் நல்வாழ்த்துகள்.", "மதிப்பிற்குரிய %s, நலமாக இருப்பீர்கள் என நம்புகிறேன். நேரம் கிடைக்கும்போது பேசலாம்."),
)

fun toneOf(key: String) = Tone.entries.find { it.key == key } ?: Tone.WARM
fun tongueOf(key: String) = TONGUES.find { it.key == key } ?: Tongue.ENGLISH

/** The ready-written message for a birthday, an anniversary, another day, or with an empty [dateKey] just to say hello. */
fun draftMessage(dateKey: String, name: String, tone: Tone = Tone.WARM, tongue: Tongue = Tongue.ENGLISH): String =
    texts.getValue(tongue to tone)[occasion(dateKey)].replace("%s", name)
