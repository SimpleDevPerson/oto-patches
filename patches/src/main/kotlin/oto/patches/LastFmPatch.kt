package oto.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction

private const val PLAYBACK = "Loto/lastfm/Playback;"
private const val UI = "Loto/lastfm/Settings;"
private const val SETTINGS_RENDER = "Lc̋;->ạ(Landroid/widget/LinearLayout;Ljava/util/List;Lіⷮ;)V"

@Suppress("unused")
val lastFmPatch = patch(
    name = "Scrobbling Last.fm",
    description = "Collega Last.fm dalle impostazioni e registra gli ascolti dei brani locali.",
    default = false,
) {
    compatibleWith(otoTarget)
    extendWith("extensions/lastfm.mpe")
    execute {
        verifyTarget()
        val create = method("avvio servizio", SERVICE, "onCreate()V", "queueState", "PlaybackHandler")
        val destroy = method("arresto servizio", SERVICE, "onDestroy()V", "$SERVICE->a̛()V")
        val event = method("eventi playback", SERVICE, "a̒(Ljava/lang/String;)V",
            "com.piyush.music.metachanged", "com.piyush.music.playstatechanged", "Lpͮ;->UNKNOWN:Lpͮ;")
        val seek = method("seek", SERVICE, "a̮(I)I", "Lo̤;->a̍(I)I")
        method("posizione", SERVICE, "a̐()I", "Lo̤;->position()I")
        method("stato audio", SERVICE, "a̔()Z", "Lo̤;->ǎ()Z")
        method("brano corrente", SERVICE, "a̋()$SONG", "$ROW->getSong()$SONG")
        val settings = method("impostazioni", SETTINGS, "onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V",
            "hub_audio", "eyebrow_playback", SETTINGS_RENDER)
        val render = settings.reference("elenco impostazioni", SETTINGS_RENDER)
        val receiver = (settings.implementation!!.instructions[render] as FiveRegisterInstruction).registerC
        create.addInstruction(create.uniqueReturn("avvio servizio"), "invoke-static/range {p0 .. p0}, $PLAYBACK->attach(Landroid/app/Service;)V")
        destroy.addInstruction(0, "invoke-static/range {p0 .. p0}, $PLAYBACK->detach(Landroid/app/Service;)V")
        event.addInstruction(0, "invoke-static/range {p0 .. p1}, $PLAYBACK->event(Landroid/app/Service;Ljava/lang/String;)V")
        seek.addInstruction(0, "invoke-static/range {p0 .. p0}, $PLAYBACK->seek(Landroid/app/Service;)V")
        settings.addInstruction(render + 1, "invoke-static {v$receiver}, $UI->add(Landroid/widget/LinearLayout;)V")
    }
}
