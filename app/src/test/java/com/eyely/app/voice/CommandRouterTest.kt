package com.eyely.app.voice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
class CommandRouterTest {
    @Test fun helpVariations() { assertEquals(VoiceCommand.Help, CommandRouter.route("What can you do?")) }
    @Test fun repeatAndStop() {
        assertEquals(VoiceCommand.Repeat, CommandRouter.route("Please repeat that"))
        assertEquals(VoiceCommand.StopSpeaking, CommandRouter.route("stop"))
    }
    @Test fun settingsCommands() {
        assertEquals(VoiceCommand.Slower, CommandRouter.route("Speak slower please"))
        assertEquals(VoiceCommand.Louder, CommandRouter.route("Increase volume"))
        assertEquals(VoiceCommand.DarkMode, CommandRouter.route("Use dark mode"))
        assertEquals(VoiceCommand.HighContrastOn, CommandRouter.route("Turn on high contrast"))
        assertEquals(VoiceCommand.HighContrastOff, CommandRouter.route("Turn off high contrast"))
        assertEquals(VoiceCommand.LargerText, CommandRouter.route("Make text bigger"))
        assertEquals(VoiceCommand.OpenSettings, CommandRouter.route("Open settings"))
        assertEquals(VoiceCommand.LanguageUrdu, CommandRouter.route("Speak in Urdu"))
    }
    @Test fun lifecycleCommands() {
        assertEquals(VoiceCommand.Sleep, CommandRouter.route("Go to sleep"))
        assertEquals(VoiceCommand.Wake, CommandRouter.route("Wake up"))
        assertEquals(VoiceCommand.Close, CommandRouter.route("Close Eyely"))
    }
    @Test fun visualAndCameraAreHonestCategories() {
        assertTrue(CommandRouter.route("What is in front of me?") is VoiceCommand.VisualQuestion)
        assertEquals(CameraAction.Start, (CommandRouter.route("Start camera") as VoiceCommand.CameraCommand).action)
        assertEquals(CameraAction.Pause, (CommandRouter.route("Pause camera") as VoiceCommand.CameraCommand).action)
        assertEquals(CameraAction.Resume, (CommandRouter.route("Resume camera") as VoiceCommand.CameraCommand).action)
        assertEquals(CameraAction.Switch, (CommandRouter.route("Switch camera") as VoiceCommand.CameraCommand).action)
        assertEquals(CameraAction.Stop, (CommandRouter.route("Stop camera") as VoiceCommand.CameraCommand).action)
        assertTrue(CommandRouter.route("Read this text") is VoiceCommand.ReadText)
        assertTrue(CommandRouter.route("Where is my bottle?") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("Tell me a joke") is VoiceCommand.Unknown)
        assertTrue(CommandRouter.route("Detect objects") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("Scan my surroundings") is VoiceCommand.VisualQuestion)
        assertTrue(CommandRouter.route("What objects are here?") is VoiceCommand.VisualQuestion)
    }
}
