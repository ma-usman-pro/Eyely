package com.eyely.app.voice

enum class CameraAction { Start, Pause, Resume, Switch, Stop }

sealed interface VoiceCommand {
    data object Help : VoiceCommand
    data object Repeat : VoiceCommand
    data object ExplainSimply : VoiceCommand
    data object StopSpeaking : VoiceCommand
    data object Slower : VoiceCommand
    data object Faster : VoiceCommand
    data object Louder : VoiceCommand
    data object Quieter : VoiceCommand
    data object DarkMode : VoiceCommand
    data object LightMode : VoiceCommand
    data object HighContrastOn : VoiceCommand
    data object HighContrastOff : VoiceCommand
    data object LargerText : VoiceCommand
    data object SmallerText : VoiceCommand
    data object ReduceAnimationsOn : VoiceCommand
    data object ReduceAnimationsOff : VoiceCommand
    data object OpenSettings : VoiceCommand
    data object GoHome : VoiceCommand
    data object Sleep : VoiceCommand
    data object Wake : VoiceCommand
    data object Close : VoiceCommand
    data object LanguageUrdu : VoiceCommand
    data object LanguageEnglish : VoiceCommand
    data class VisualQuestion(val raw: String) : VoiceCommand
    data class ReadText(val raw: String) : VoiceCommand
    data class CameraCommand(val raw: String, val action: CameraAction) : VoiceCommand
    data object ContinueReading : VoiceCommand
    data object Greeting : VoiceCommand
    data object HowAreYou : VoiceCommand
    data object HistoricalQuestion : VoiceCommand
    data object AmbiguousReference : VoiceCommand
    data class FindObject(val raw: String) : VoiceCommand
    data object Thanks : VoiceCommand
    data class ColourQuestion(val raw: String) : VoiceCommand
    data class FollowUp(val raw: String) : VoiceCommand
    data class Clarify(val raw: String) : VoiceCommand
    data class UnsupportedGeneral(val raw: String) : VoiceCommand
    data class Unknown(val raw: String) : VoiceCommand
}

object CommandRouter {
    fun route(input: String): VoiceCommand {
        // Urdu-script visual questions (normalize() would strip the script).
        if (input.contains("سامنے") || input.contains("نظر آ") || input.contains("دیکھ")) {
            return VoiceCommand.VisualQuestion(input)
        }
        var text = normalize(input)
        // Users naturally say "Eyely, what is in front of me?" in one breath.
        if (text.startsWith("eyely ")) text = text.removePrefix("eyely ").trim()
        if (text.isBlank()) return VoiceCommand.Unknown(input)
        fun has(vararg phrases: String) = phrases.any { text == it || text.contains(it) }
        return when {
            has("close eyely", "exit eyely", "quit eyely", "close the app", "shut down eyely") -> VoiceCommand.Close
            has("go to sleep", "sleep now", "stop listening", "put eyely to sleep", "eyely sleep", "goodbye", "good bye", "see you later", "that is all", "thats all") -> VoiceCommand.Sleep
            has("wake up", "wake eyely", "start listening") -> VoiceCommand.Wake
            has("stop speaking", "be quiet", "stop talking", "stop reading") || text == "stop" -> VoiceCommand.StopSpeaking
            has("looking for my", "looking for the", "help me find", "can you find", "find my", "where is my", "where are my") -> VoiceCommand.FindObject(input)
            has("what can you do", "help me", "your commands", "what can you help", "how can you help") || text == "help" -> VoiceCommand.Help
            has("repeat that", "say that again", "read it again", "read that again", "what did you just say", "what did you say", "i didnt understand", "i did not understand", "didnt understand", "repeat") -> VoiceCommand.Repeat
            has("explain it more simply", "explain simply", "simpler please") -> VoiceCommand.ExplainSimply
            has("speak slower", "slower please", "reduce speaking speed", "slow down") -> VoiceCommand.Slower
            has("speak faster", "faster please", "increase speaking speed", "speed up") -> VoiceCommand.Faster
            has("speak louder", "increase volume", "volume up", "louder") -> VoiceCommand.Louder
            has("speak quieter", "decrease volume", "reduce volume", "volume down", "quieter", "softer") -> VoiceCommand.Quieter
            has("dark mode", "dark theme") -> VoiceCommand.DarkMode
            has("light mode", "light theme") -> VoiceCommand.LightMode
            has("turn off high contrast", "disable high contrast", "high contrast off") -> VoiceCommand.HighContrastOff
            has("high contrast", "increase contrast") -> VoiceCommand.HighContrastOn
            has("larger text", "increase text", "bigger text", "make text bigger") -> VoiceCommand.LargerText
            has("smaller text", "decrease text", "reduce text", "make text smaller") -> VoiceCommand.SmallerText
            has("turn off reduce animations", "allow animations", "animations on") -> VoiceCommand.ReduceAnimationsOff
            has("reduce animations", "less animation", "turn off animations") -> VoiceCommand.ReduceAnimationsOn
            has("open settings", "accessibility settings") || text == "settings" -> VoiceCommand.OpenSettings
            has("go home", "home screen", "back to home") || text == "home" -> VoiceCommand.GoHome
            has("speak in urdu", "change language to urdu", "urdu language") || text == "urdu" -> VoiceCommand.LanguageUrdu
            has("speak in english", "change language to english", "english language") || text == "english" -> VoiceCommand.LanguageEnglish
            has("switch camera", "change camera", "front camera", "rear camera", "back camera", "flip camera") -> VoiceCommand.CameraCommand(input, CameraAction.Switch)
            has("pause camera", "pause the camera") -> VoiceCommand.CameraCommand(input, CameraAction.Pause)
            has("resume camera", "resume the camera", "continue camera") -> VoiceCommand.CameraCommand(input, CameraAction.Resume)
            has("stop camera", "turn off camera", "camera off", "close camera") -> VoiceCommand.CameraCommand(input, CameraAction.Stop)
            has("start camera", "turn on camera", "camera on", "open camera", "activate camera", "camera kholo", "camera chalao") -> VoiceCommand.CameraCommand(input, CameraAction.Start)
            has("continue reading", "read the next", "next part", "keep reading", "continue") -> VoiceCommand.ContinueReading
            text in setOf("hello", "hi", "hey", "hello eyely", "hi eyely", "assalamualaikum", "salam") -> VoiceCommand.Greeting
            has("thank you", "thanks", "shukriya", "great job", "well done") -> VoiceCommand.Thanks
            has("how are you", "how is it going", "how do you feel") -> VoiceCommand.HowAreYou
            has("what did you see earlier", "what did you see before", "seen earlier", "saw earlier", "a moment ago", "previous view", "last time you looked") -> VoiceCommand.HistoricalQuestion
            has("same object", "same thing i showed", "pehle wala", "wahi cheez") -> VoiceCommand.HistoricalQuestion
            has("tell me more", "can you tell me more", "more about it", "aur batao", "aur bataein", "what else can you see", "what else do you see", "anything else", "aur kya nazar", "aur kya hai") -> VoiceCommand.FollowUp(input)
            has("what about the other one", "the other one", "other one", "dusra wala", "doosra wala", "what about this one", "what about that one") -> VoiceCommand.FollowUp(input)
            has("what is beside it", "what is next to it", "beside it", "next to it", "is ke paas", "iske paas", "us ke paas") -> VoiceCommand.FollowUp(input)
            has("what is this", "whats this", "what is that", "whats that", "ye kya hai", "yeh kya hai", "wo kya hai", "tell me what you noticed", "what did you notice", "what have you noticed", "kya nazar aya", "kya dikh raha") -> VoiceCommand.VisualQuestion(input)
            has("can you read this", "read this", "parh do", "ye parho", "yeh parho") -> VoiceCommand.ReadText(input)
            text in setOf("where is it", "where is that", "what about it") -> VoiceCommand.AmbiguousReference
            // --- Compositional intent understanding (not phrase matching) ---
            // Signals are combined: action words + scene/object/text nouns.
            else -> classifyIntent(text, input)
        }
    }
    private val visualVerbs = setOf("see","look","looking","describe","find","show","tell","check","scan","detect","identify","spot","notice")
    private val sceneNouns = setOf("front","around","surroundings","surrounding","nearby","ahead","room","scene","view","outside","here","there")
    private val textNouns = setOf("read","written","writing","sign","signboard","text","board","words","label","poster","document","page")
    private val objectWords = setOf("bottle","watch","keys","key","wallet","charger","glasses","bag","phone","chair","table","person","cup","book","car","dog","cat","door","laptop","keyboard","mouse","remote","sofa","bed","bicycle","umbrella","handbag","backpack","glass","object","thing","item")
    private val romanVisual = setOf("samne","nazar","dekho","aage","idhar","udhar","kahan","kidhar")

    private fun classifyIntent(text: String, input: String): VoiceCommand {
        val words = text.split(" ").filter { it.isNotBlank() }.toSet()
        fun anyOf(set: Set<String>) = words.any { it in set }
        val hasObject = anyOf(objectWords)
        val pronounRef = words.any { it in setOf("it","that","this","one","them","those","these") }
        // Colour questions need a fresh frame + detection box sampling.
        if ("colour" in words || "color" in words || "rang" in words) return VoiceCommand.ColourQuestion(input)
        // Text reading intent.
        if (anyOf(textNouns) && (anyOf(setOf("read","what","tell","can","does","say","written","writing")) || "sign" in words)) {
            return VoiceCommand.ReadText(input)
        }
        // Follow-ups referring to the previous visual answer.
        if ((pronounRef && anyOf(setOf("closer","near","far","left","right","more","where","about","next","beside","behind","thing"))) ||
            (pronounRef && text.startsWith("what is")) ||
            text.startsWith("what about") || text.startsWith("and ") || "tell me more" in text) {
            return VoiceCommand.FollowUp(input)
        }
        // Object finding / describing a named object.
        if (hasObject && (anyOf(visualVerbs) || anyOf(setOf("where","is","are","seen","nearby","my","describe","find")))) {
            return VoiceCommand.VisualQuestion(input)
        }
        // Scene description: visual verb + scene noun, or looking-at phrasing.
        if ((anyOf(visualVerbs) && anyOf(sceneNouns)) || "looking at" in text ||
            (anyOf(setOf("describe","tell")) && anyOf(sceneNouns)) || anyOf(romanVisual)) {
            return VoiceCommand.VisualQuestion(input)
        }
        if (anyOf(setOf("anything","something")) && anyOf(sceneNouns)) {
            return VoiceCommand.VisualQuestion(input)
        }
        if (anyOf(visualVerbs) && anyOf(setOf("what","anything","something","objects","people"))) {
            return VoiceCommand.VisualQuestion(input)
        }
        if (hasObject && words.size <= 3) return VoiceCommand.VisualQuestion(input)
        if (text in setOf("this", "that", "this one", "that one")) return VoiceCommand.VisualQuestion(input)
        // General knowledge: no connected backend/LLM exists in this app.
        if (words.firstOrNull() in setOf("who","when","why","which") ||
            text.startsWith("what is the") || text.startsWith("how many days") || text.startsWith("tell me about") ||
            (text.startsWith("what is ") && !hasObject && !anyOf(sceneNouns)) ||
            (text.startsWith("how does") || text.startsWith("how do"))) {
            return VoiceCommand.UnsupportedGeneral(input)
        }
        return VoiceCommand.Clarify(input)
    }

    fun normalize(input: String): String = input.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
}
