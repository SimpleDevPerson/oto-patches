package oto.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction

private const val BOTTOM_NAV = "Lcom/piyush/music/widget/OtoBottomNavigationView;"
private const val MATERIAL_NAV = "Lј̠;"
private const val NAV_ITEM = "Lј̕;"
private const val NATIVE_BACKGROUND = "Landroid/view/View;->setBackground(Landroid/graphics/drawable/Drawable;)V"
private const val MENU_VIEW = "getMenuViewGroup()Landroid/view/ViewGroup;"
private const val SELECTED = "Landroid/view/View;->setSelected(Z)V"
private const val NAV_STYLE = "Loto/navigation/FloatingNavigation;"
private const val LAYOUT_CHOICE = "Loto/navigation/LayoutChoice;"
private const val FLOATING_PLAYER = "Loto/navigation/FloatingPlayer;"
private const val MINI_GLOW = "Loto/navigation/MiniPlayerGlow;"
private const val THEME_PAGE = "Lcom/piyush/music/fragments/theme/ThemeFragment;"
private const val SUB_SETTINGS = "Lօؑ;"
private const val SETTINGS_RENDER = "Lc̋;->ạ(Landroid/widget/LinearLayout;Ljava/util/List;Lіⷮ;)V"
private const val VIEW_CREATED = "onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V"
private const val MINI_PLAYER = "Lcom/piyush/music/fragments/player/miniplayer/MiniPlayerFragment;"
private const val MINI_SUPER = "La̒;->$VIEW_CREATED"
private const val MINI_ADAPTER = "Lj٘;"
private const val MINI_ROW = "Ljٛ;"
private const val MINI_COVER = "$MINI_ROW->a̛:Lcom/piyush/music/widget/player/SquareImageView;"
private const val SHEET_SHAPE = "Lcܼ;"
private const val SHEET_LAYOUT = "Lcom/piyush/music/widget/expandablesearchview/ClippableRoundedCornerLayout;"
private const val MEDIA_METADATA = "Landroid/media/MediaMetadata;"
private const val SET_METADATA = "Landroid/media/session/MediaSession;->setMetadata($MEDIA_METADATA)V"
private const val DRAW_CHILDREN = "Landroid/view/View;->dispatchDraw(Landroid/graphics/Canvas;)V"
private const val ADD_SHEET_PATH = "Landroid/graphics/Path;->addRoundRect(Landroid/graphics/RectF;[FLandroid/graphics/Path\$Direction;)V"

@Suppress("unused")
val floatingNavigationPatch = patch(
    name = "Barra di navigazione fluttuante",
    description = "Aggiunge una scelta tra barra fluttuante, layout originale e barra con mini player fluttuante.",
    default = false,
) {
    compatibleWith(otoTarget)
    extendWith("extensions/navigation.mpe")
    execute {
        verifyTarget()
        val constructor = method("barra inferiore di Oto", BOTTOM_NAV,
            "<init>(Landroid/content/Context;Landroid/util/AttributeSet;)V", NATIVE_BACKGROUND,
            "Liͤ;->a̍(Landroid/view/View;Lpⷭ;)V", "Landroid/graphics/drawable/GradientDrawable;->setColor(Landroid/content/res/ColorStateList;)V")
        method("contenitore delle schede", MATERIAL_NAV, MENU_VIEW, "$MATERIAL_NAV->ā:Lc۬;")
        for (setter in listOf("setLabelVisibilityMode(I)V", "setItemActiveIndicatorEnabled(Z)V")) {
            method("stile della scheda inferiore", MATERIAL_NAV, setter, "$MATERIAL_NAV->ā:Lc۬;")
        }
        val selection = method("selezione della scheda inferiore", NAV_ITEM, "setChecked(Z)V",
            SELECTED, "Landroid/view/View;->refreshDrawableState()V")
        selection.addInstruction(selection.reference("aggiornamento della scheda attiva", SELECTED) + 1,
            "invoke-static/range {p0 .. p0}, $NAV_STYLE->selectionChanged(Landroid/view/View;)V")
        val feedback = method("feedback al tocco della scheda inferiore", NAV_ITEM, "á()V",
            NATIVE_BACKGROUND, "Landroid/view/View;->setDefaultFocusHighlightEnabled(Z)V",
            "Landroid/view/View;->setForeground(Landroid/graphics/drawable/Drawable;)V",
            "Landroid/graphics/drawable/RippleDrawable;-><init>(Landroid/content/res/ColorStateList;Landroid/graphics/drawable/Drawable;Landroid/graphics/drawable/Drawable;)V")
        feedback.addInstruction(feedback.uniqueReturn("feedback al tocco della scheda inferiore"),
            "invoke-static/range {p0 .. p0}, $NAV_STYLE->feedbackChanged(Landroid/view/View;)V")
        val finish = constructor.uniqueReturn("barra inferiore di Oto")
        constructor.addInstructions(finish, """
            invoke-static {p0}, $LAYOUT_CHOICE->useFloatingNavigation(Landroid/view/View;)Z
            move-result v0
            if-eqz v0, :native_layout
            const/4 v1, 0x2
            invoke-virtual {p0, v1}, $MATERIAL_NAV->setLabelVisibilityMode(I)V
            const/4 v1, 0x0
            invoke-virtual {p0, v1}, $MATERIAL_NAV->setItemActiveIndicatorEnabled(Z)V
            invoke-virtual {p0}, $MATERIAL_NAV->$MENU_VIEW
            move-result-object v0
            invoke-static {p0, v0}, $NAV_STYLE->install(Landroid/view/ViewGroup;Landroid/view/ViewGroup;)V
        """, ExternalLabel("native_layout", constructor.implementation!!.instructions[finish]))

        method("sezione Palette personalizzata", THEME_PAGE, "a̧()Ljava/util/List;",
            "eyebrow_palette", "Loؙ;-><init>(Ljava/lang/String;I)V", "Loؖ;-><init>(Lօⷻ;)V")
        val settings = method("pagina Temi e colori", SUB_SETTINGS, VIEW_CREATED, SETTINGS_RENDER,
            "$SUB_SETTINGS->a̧()Ljava/util/List;", "highlightKey")
        val render = settings.reference("gruppi di Temi e colori", SETTINGS_RENDER)
        val container = (settings.implementation!!.instructions[render] as FiveRegisterInstruction).registerC
        settings.addInstruction(render + 1,
            "invoke-static {v$container, p0}, $LAYOUT_CHOICE->addThemeSection(Landroid/widget/LinearLayout;Ljava/lang/Object;)V")

        val miniPlayer = method("contenuto del player ridotto", MINI_PLAYER, VIEW_CREATED, MINI_SUPER,
            "Lcom/piyush/music/widget/viewpager2/ViewPager2;->setPositionsToJump(I)V")
        miniPlayer.addInstruction(miniPlayer.reference("creazione del player ridotto", MINI_SUPER) + 1,
            "invoke-static/range {p1 .. p1}, $FLOATING_PLAYER->prepareMiniPlayer(Landroid/view/View;)V")
        val inflateMiniRow = "$MINI_ROW->á(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;)$MINI_ROW"
        val miniRow = method("creazione della miniatura del player ridotto", MINI_ADAPTER,
            "a̍(Landroid/view/ViewGroup;I)Lо̸;", inflateMiniRow,
            "Lοّ;-><init>(Lpܼ;)V", "$MINI_ROW->a̜:Landroidx/constraintlayout/widget/ConstraintLayout;")
        method("campo copertina del player ridotto", MINI_ADAPTER, "ȃ(Lо̸;)V", MINI_COVER)
        miniRow.addInstructions(miniRow.reference("layout della miniatura", inflateMiniRow) + 2, """
            iget-object v0, p1, $MINI_COVER
            invoke-static {v0}, $FLOATING_PLAYER->roundArtwork(Landroid/view/View;)V
        """)
        val sheet = method("contorno del player", SHEET_SHAPE, "â(F)V", ADD_SHEET_PATH,
            "$SHEET_SHAPE->à:$SHEET_LAYOUT", "$SHEET_LAYOUT->a̛:Landroid/graphics/Path;")
        sheet.replaceInstruction(sheet.reference("disegno del contorno del player", ADD_SHEET_PATH),
            "invoke-static {v0, v3, v1, v2, p1}, $FLOATING_PLAYER->addSheetShape(Landroid/graphics/Path;Landroid/graphics/RectF;[FLandroid/graphics/Path\$Direction;Landroid/view/View;)V")

        val metadata = method("copertina del brano attivo", "Ljͧ;",
            "ả(Landroid/support/v4/media/MediaMetadataCompat;)V", SET_METADATA,
            "Landroid/support/v4/media/MediaMetadataCompat;->a̕()$MEDIA_METADATA")
        metadata.addInstruction(metadata.reference("pubblicazione della copertina", SET_METADATA) + 1,
            "invoke-static/range {p1 .. p1}, $MINI_GLOW->onMetadata($MEDIA_METADATA)V")
        val backdrop = method("sfondo del player ridotto", SHEET_LAYOUT, "dispatchDraw(Landroid/graphics/Canvas;)V",
            DRAW_CHILDREN, "Landroid/graphics/Canvas;->clipPath(Landroid/graphics/Path;)Z",
            "Landroid/graphics/Canvas;->drawColor(I)V")
        val clippedDraw = backdrop.reference("contenuto del player dopo il ritaglio", DRAW_CHILDREN, 0, 2)
        backdrop.replaceInstruction(clippedDraw, "invoke-static {p0, p1}, $MINI_GLOW->draw(Landroid/view/View;Landroid/graphics/Canvas;)V")
        backdrop.addInstruction(clippedDraw + 1, "invoke-super {p0, p1}, $DRAW_CHILDREN")
    }
}
