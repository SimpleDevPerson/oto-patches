package oto.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel

private const val EXT = "Loto/queue/QueueRuntime;"
private const val HELPER = "Loؔ;"
private const val STATE = "Lo⳱;"
private const val SNAPSHOT = "Lo⳯;"
private const val COMMANDS = "Ljި;"
private const val HANDLER = "Lo̩;"
private const val RESTORER = "Lo⃮;"
private const val SYSTEM_PLAYER = "Lι͟;"
private const val QUEUE_ADAPTER = "Lo⃑;"
private const val QUEUE_HOLDER = "Lo⃐;"
private const val ACTIVE_ROW = "Lοⷡ;"
private const val SET_NEXT_PLAYER = "Landroid/media/MediaPlayer;->setNextMediaPlayer(Landroid/media/MediaPlayer;)V"
private const val ARMED_SONG = "Lϲ͓;->a̅:$SONG"
private const val SHUFFLE = "$HELPER->a̛(ILjava/util/List;)V"
private const val SELECT = "$SERVICE->a̜(Ljava/lang/Boolean;)Z"
private const val STATE_FIELD = "$STATE->a̅:I"
private const val EDIT = "$EXT->canEdit(II)Z"

@Suppress("unused")
val priorityQueuePatch = patch(
    name = "Coda prioritaria",
    description = "Dà precedenza alla coda manuale durante la riproduzione casuale.",
    default = false,
) {
    compatibleWith(otoTarget)
    extendWith("extensions/queue.mpe")
    execute {
        verifyTarget()
        val create = method("avvio coda", SERVICE, "onCreate()V", "queueState", "PlaybackHandler")
        val destroy = method("arresto coda", SERVICE, "onDestroy()V", "$SERVICE->a̛()V")
        val explicit = method("comando casuale", COMMANDS, "a̋(ILjava/lang/String;Ljava/util/List;)V",
            SHUFFLE, "Ljava/util/Random;->nextInt(I)I")
        val launch = method("scorciatoia casuale", SERVICE, "a̅(${SERVICE}Landroid/content/Intent;)V",
            "com.piyush.musicintentextra.playlisttype", "Lаޫ;-><init>(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)V")
        val shortcut = method("esecuzione scorciatoia", "Lаޫ;", "run()V", SHUFFLE)
        val shuffle = method("inizializzazione casuale", HELPER, "a̛(ILjava/util/List;)V",
            "$STATE->ā()V", "$STATE->à()$SNAPSHOT", "com.piyush.music.queuechanged")
        val add = method("aggiunta manuale", HELPER, "à(ILjava/util/List;)V",
            "$STATE->a̅(Ljava/util/List;)Ljava/util/ArrayList;", "Ljava/util/ArrayList;->addAll(ILjava/util/Collection;)Z",
            "com.piyush.music.queuechanged")
        val next = method("selezione successivo", HELPER, "a̖(Z)I", STATE_FIELD, "$STATE->á()Z")
        val terminal = method("fine sequenza", STATE, "á()Z", STATE_FIELD, "$STATE->ã:Ljava/util/ArrayList;")
        val post = method("comandi in attesa", SERVICE, "ḁ(IZLpͮ;)V",
            "Landroid/os/Handler;->removeMessages(I)V", "Landroid/os/Handler;->obtainMessage(IIILjava/lang/Object;)Landroid/os/Message;")
        val transition = method("transizioni player", HANDLER, "handleMessage(Landroid/os/Message;)V",
            "Landroid/os/Message;->arg1:I", "$SERVICE->a̓:I", "Lpͮ;->AUTOPLAY:Lpͮ;", "com.piyush.music.metachanged")
        val select = method("impostazione sorgente", SERVICE, "a̦(${SERVICE}IZI)V", STATE_FIELD, SELECT,
            "com.piyush.music.metachanged")
        val preload = method("precaricamento", SERVICE, "ą()V",
            "$HELPER->a̖(Z)I", "Lo̤;->å($SONG)V", "$SERVICE->a̓:I")
        val crossfade = method("inizio crossfade", "Lϲ͓;", "à(J)V", ARMED_SONG, "Lс֫;->a̝()V")
        val armSystem = method("precaricamento MediaPlayer", SYSTEM_PLAYER, "å($SONG)V",
            SET_NEXT_PLAYER, "$SYSTEM_PLAYER->ã(Landroid/media/MediaPlayer;$SONG)Z")
        val playSystem = method("passaggio MediaPlayer", SYSTEM_PLAYER, "onCompletion(Landroid/media/MediaPlayer;)V",
            "$SYSTEM_PLAYER->à(Landroid/media/MediaPlayer;)V", "Leܵ;->á:Leܵ;")
        val playFfmpeg = method("passaggio gapless FFmpeg", "Lе͛;", "a̐(Lj̉;I)V", ARMED_SONG, "Lϲ͑;->ARMED_PLAYLIST:Lϲ͑;")
        val move = method("riordino manuale", COMMANDS, "å(II)V", STATE_FIELD, "com.piyush.music.queuechanged")
        val remove = method("rimozione manuale", COMMANDS, "ȁ(I)V", "$STATE->ã(I)V", "com.piyush.music.queuechanged")
        val toggle = method("cambio modalità casuale", SERVICE, "a̴()V", "$STATE->ā()V", "com.piyush.music.queuechanged")
        val encode = method("serializzazione coda", "Lo⃜;", "á(Ljava/util/List;)Ljava/lang/String;",
            "$ROW->getSong()$SONG", "$SONG->getId()J")
        val restoreRows = method("ricostruzione coda", RESTORER, "à(Ljava/util/List;Ljava/util/Map;)Ljava/util/ArrayList;",
            "Ljava/util/Map;->get(Ljava/lang/Object;)Ljava/lang/Object;", "$ROW-><init>(${SONG}J)V",
            "Lpֿ;->à:Ljava/util/concurrent/atomic/AtomicLong;")
        val restore = method("ripristino coda", RESTORER, "â(Lϲ̍;)Ljava/lang/Object;",
            "$STATE->ã:Ljava/util/ArrayList;", "$STATE->ā:Ljava/util/ArrayList;", STATE_FIELD)
        val row = method("riga coda", QUEUE_ADAPTER, "a̕(Lо̸;Ljava/lang/Object;ILjava/util/List;)V",
            "$QUEUE_HOLDER->a̞(${ROW}Lо֜;)V", "$QUEUE_HOLDER->a̟()Landroid/widget/TextView;")
        val activeRow = method("aggiornamento riga coda", ACTIVE_ROW, "a̚(JLjava/lang/Boolean;)V",
            "$ACTIVE_ROW->a̛(J)Z", "Lοّ;->a̔:Lpܼ;")

        create.addInstruction(create.uniqueReturn("avvio coda"), "invoke-static/range {p0 .. p0}, $EXT->attach(Landroid/app/Service;)V")
        destroy.addInstruction(0, "invoke-static/range {p0 .. p0}, $EXT->detach(Landroid/app/Service;)V")
        val random = explicit.reference("indice casuale", "Ljava/util/Random;->nextInt(I)I")
        explicit.addInstruction(random, "invoke-static {}, $EXT->explicitShuffle()V")
        val collection = launch.reference("sorgente scorciatoia Shuffle all", "Ljava/util/ArrayList;-><init>(Ljava/util/Collection;)V")
        launch.addInstructions(collection + 1, """
            invoke-static {v3}, $EXT->tagShortcut(Ljava/util/ArrayList;)Ljava/util/ArrayList;
            move-result-object v3
        """)
        shortcut.addInstruction(shortcut.reference("scorciatoia Shuffle all", SHUFFLE),
            "invoke-static {v0}, $EXT->shortcutShuffle(Ljava/util/List;)V")
        shuffle.addInstruction(shuffle.reference("snapshot casuale", "$STATE->à()$SNAPSHOT"),
            "invoke-static {p1}, $EXT->start(Ljava/lang/Object;)V")
        val newRows = add.reference("creazione nuove occorrenze", "$STATE->a̅(Ljava/util/List;)Ljava/util/ArrayList;")
        add.addInstructions(newRows + 2, """
            invoke-static {v1, p2, p1}, $EXT->insert(Ljava/lang/Object;Ljava/util/List;I)I
            move-result p1
        """)
        next.addInstructions(0, """
            invoke-static {p0, p1}, $EXT->next(Ljava/lang/Object;Z)I
            move-result v0
            if-ltz v0, :original
            return v0
        """, ExternalLabel("original", next.implementation!!.instructions.first()))
        terminal.addInstructions(0, """
            invoke-static {p0}, $EXT->terminal(Ljava/lang/Object;)I
            move-result v0
            if-ltz v0, :original
            return v0
        """, ExternalLabel("original", terminal.implementation!!.instructions.first()))
        post.replaceInstruction(post.reference("doppio successivo", "Landroid/os/Handler;->removeMessages(I)V", 2, 3),
            "invoke-static {v0, v1, p0, p3}, $EXT->removePendingNext(Landroid/os/Handler;ILandroid/app/Service;Ljava/lang/Object;)V")
        val handoff = transition.reference("indice precaricato", "$SERVICE->a̓:I")
        // The native branch targets this read. Replacing it keeps the label on the first new instruction.
        transition.replaceInstruction(handoff, "invoke-static {v0}, $EXT->recoverStalePreload(Landroid/app/Service;)Z")
        transition.addInstructions(handoff + 1, """
            move-result p1
            if-eqz p1, :original
            return-void
            :original
            iget p1, v0, $SERVICE->a̓:I
        """)
        val requested = transition.reference("indice comando playback", "Landroid/os/Message;->arg1:I", 2, 3)
        transition.addInstructions(requested + 1, """
            invoke-static {v0, v1, v9}, $EXT->resolveNext(Landroid/app/Service;ILjava/lang/Object;)I
            move-result v1
        """)
        val handoffCursor = transition.reference("commit di un precaricamento", STATE_FIELD, 3, 4)
        transition.addInstruction(handoffCursor + 1, "invoke-static {v3}, $EXT->consume(Ljava/lang/Object;)Z")
        select.addInstruction(select.reference("scrittura cursore", STATE_FIELD),
            "invoke-static {v3}, $EXT->beginSelection(Ljava/lang/Object;)V")
        val preparedSelection = select.reference("risultato nuovo brano", SELECT)
        select.addInstruction(preparedSelection + 2, "invoke-static {p1}, $EXT->settleSelection(Z)V")
        preload.addInstruction(preload.reference("sorgente da precaricare", "Lo̤;->å($SONG)V", 1, 2),
            "invoke-static {p0, v0, v2}, $EXT->recordPreload(Landroid/app/Service;ILjava/lang/Object;)V")
        armSystem.addInstruction(armSystem.reference("MediaPlayer già preparato", SET_NEXT_PLAYER, 1, 2),
            "invoke-static {v1}, $EXT->systemPrepared(Landroid/media/MediaPlayer;)V")
        playSystem.addInstruction(playSystem.reference("MediaPlayer subentrato", "$SYSTEM_PLAYER->à(Landroid/media/MediaPlayer;)V"),
            "invoke-static {p1}, $EXT->systemHandoff(Landroid/media/MediaPlayer;)V")
        val nextFfmpeg = playFfmpeg.reference("brano gapless subentrato", ARMED_SONG)
        playFfmpeg.addInstructions(nextFfmpeg - 1, """
            iget-object v0, p2, $ARMED_SONG
            invoke-static {v0}, $EXT->nativeHandoff(Ljava/lang/Object;)V
        """)
        crossfade.addInstructions(0, """
            iget-object v0, p0, $ARMED_SONG
            invoke-static {v0}, $EXT->allowCrossfade(Ljava/lang/Object;)Z
            move-result v0
            if-nez v0, :original
            return-void
        """, ExternalLabel("original", crossfade.implementation!!.instructions.first()))
        move.guardEdit("p0, p1")
        remove.guardEdit("p0, p0")
        toggle.addInstruction(0, "invoke-static/range {p0 .. p0}, $EXT->leaveScope(Landroid/app/Service;)V")
        val songId = encode.reference("id persistito", "$SONG->getId()J")
        encode.removeInstruction(songId)
        encode.removeInstruction(songId - 1)
        encode.replaceInstruction(songId - 2, "invoke-static {v3}, $EXT->storeId(Ljava/lang/Object;)J")
        restoreRows.addInstructions(0, """
            iget-object v0, p0, $RESTORER->ã:Lpֿ;
            iget-object v0, v0, Lpֿ;->à:Ljava/util/concurrent/atomic/AtomicLong;
            invoke-static {p1, p2, v0}, $EXT->restore(Ljava/util/List;Ljava/util/Map;Ljava/util/concurrent/atomic/AtomicLong;)Ljava/util/ArrayList;
            move-result-object v0
            return-object v0
        """)
        val restoredIndex = restore.reference("cursore ripristinato", STATE_FIELD)
        restore.addInstruction(restoredIndex + 1, "invoke-static {v3}, $EXT->relink(Ljava/lang/Object;)V")
        row.addInstruction(row.reference("numero riga coda", "$QUEUE_HOLDER->a̟()Landroid/widget/TextView;"),
            "invoke-static {p1, p3}, $EXT->decorate(Ljava/lang/Object;I)V")
        activeRow.addInstructions(0, """
            instance-of v0, p0, $QUEUE_HOLDER
            if-eqz v0, :original
            invoke-static {p0}, $EXT->decorateCurrent(Ljava/lang/Object;)V
        """, ExternalLabel("original", activeRow.implementation!!.instructions.first()))
    }
}

private fun MutableMethod.guardEdit(registers: String) {
    addInstructions(0, """
        invoke-static {$registers}, $EDIT
        move-result v0
        if-nez v0, :original
        return-void
    """, ExternalLabel("original", implementation!!.instructions.first()))
}
