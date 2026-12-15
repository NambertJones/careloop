package com.careloop.app

import com.careloop.core.Lang

/** Patient and caregiver screen text. The Tamil and Hindi wording still needs a fluent reviewer. */
class Words(private val l: Lang) {
    private fun t(en: String, ta: String, hi: String) = when (l) { Lang.EN -> en; Lang.TA -> ta; Lang.HI -> hi }

    val today = t("Today", "இன்று", "आज")
    val plan = t("My plan", "என் திட்டம்", "मेरी योजना")
    val scan = t("Check strip", "மருந்தை சரிபார்", "दवा जाँचें")
    val teach = t("Tell me", "சொல்லுங்கள்", "बताइए")
    val taken = t("I took it", "எடுத்துவிட்டேன்", "ले ली")
    val takenDone = t("Taken", "எடுத்தாயிற்று", "ले ली गई")
    val missed = t("Missed", "தவறியது", "छूट गई")
    val listen = t("Read it to me", "படித்துக் காட்டு", "पढ़कर सुनाओ")
    val noDoses = t("No medicines today", "இன்று மருந்து இல்லை", "आज कोई दवा नहीं")
    val dos = t("Do", "செய்ய வேண்டியவை", "क्या करें")
    val donts = t("Avoid", "தவிர்க்க வேண்டியவை", "क्या न करें")
    val scanHint = t("Hold the strip's name in front of the camera", "மருந்தின் பெயர் தெரியும்படி கேமரா முன் பிடிக்கவும்", "दवा का नाम कैमरे के सामने रखें")
    val check = t("Check this strip", "இதைச் சரிபார்", "यह दवा जाँचें")
    val answer = t("Tap and speak", "தட்டிவிட்டுப் பேசவும்", "दबाकर बोलें")
    val stop = t("I'm done", "முடிந்தது", "हो गया")
    val thinking = t("Listening to your answer", "உங்கள் பதிலைக் கேட்கிறேன்", "आपका जवाब सुन रहा हूँ")
    val typeAnswer = t("Or type your answer", "அல்லது தட்டச்சு செய்யவும்", "या जवाब लिखें")
    val submit = t("Check my answer", "பதிலைச் சரிபார்", "जवाब जाँचें")
    val next = t("Next medicine", "அடுத்த மருந்து", "अगली दवा")
    val again = t("Try again", "மீண்டும் முயற்சி", "फिर कोशिश करें")
    val allUnderstood = t("You know how to take all your medicines", "எல்லா மருந்துகளையும் எப்படி எடுப்பது என்று உங்களுக்குத் தெரியும்", "आपको सभी दवाएँ लेने का तरीका पता है")
    val askPerson = t("Please ask your doctor or pharmacist to explain this medicine once more.", "இந்த மருந்தைப் பற்றி மருத்துவர் அல்லது மருந்தாளரிடம் மீண்டும் கேட்கவும்.", "कृपया डॉक्टर या फार्मासिस्ट से यह दवा फिर समझ लें।")
    val noVoice = t("This phone has no voice for this language. Install one in the phone's text-to-speech settings", "இந்த மொழிக்கான குரல் இந்த ஃபோனில் இல்லை. ஃபோன் அமைப்புகளில் நிறுவவும்", "इस भाषा की आवाज़ फ़ोन में नहीं है। फ़ोन की सेटिंग में इंस्टॉल करें")
    val noSpeechPack = t("Voice needs the speech pack from Settings. You can type for now", "பேச, அமைப்புகளில் பேச்சுத் தொகுப்பைப் பதிவிறக்கவும். இப்போது தட்டச்சு செய்யலாம்", "बोलने के लिए सेटिंग से स्पीच पैक डाउनलोड करें। अभी लिख सकते हैं")
    val missedTitle = t("You missed a dose", "ஒரு வேளை மருந்து தவறிவிட்டது", "एक खुराक छूट गई")
    val doctorSays = t("Doctor's words", "மருத்துவர் சொன்னது", "डॉक्टर के शब्द")
    val pharmacy = t("At the pharmacy", "மருந்தகத்தில்", "दवा की दुकान पर")
    val missedHelp = t("Don't take a double dose. Ask your doctor or pharmacist what to do.", "இரட்டிப்பாக எடுக்க வேண்டாம். என்ன செய்வது என்று மருத்துவர் அல்லது மருந்தாளரிடம் கேட்கவும்.", "दोगुनी खुराक न लें। क्या करना है, डॉक्टर या फार्मासिस्ट से पूछें।")

    fun timeFor(slot: String) = t("$slot medicine time", "$slot மருந்து நேரம்", "$slot की दवा का समय")
    fun patientMissed(name: String) = t("${name.ifBlank { "Patient" }} missed a dose", "${name.ifBlank { "நோயாளி" }}: ஒரு வேளை மருந்து தவறிவிட்டது", "${name.ifBlank { "मरीज़" }}: एक खुराक छूट गई")
    fun heard(text: String) = t("I heard: $text", "நான் கேட்டது: $text", "मैंने सुना: $text")
    fun pharmacyStatus(s: String, note: String) = when (s) {
        "dispensed" -> t("Given to you", "கொடுக்கப்பட்டது", "दे दी गई")
        "out_of_stock" -> t("Out of stock", "இருப்பில் இல்லை", "उपलब्ध नहीं")
        "substitute" -> t("Substitute suggested: $note. Wait for the doctor.", "மாற்று மருந்து பரிந்துரை: $note. மருத்துவர் சொல்லும் வரை காத்திருக்கவும்.", "दूसरी दवा का सुझाव: $note। डॉक्टर की पुष्टि का इंतज़ार करें।")
        else -> null
    }
}
