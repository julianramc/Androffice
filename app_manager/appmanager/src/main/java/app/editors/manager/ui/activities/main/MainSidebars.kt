package app.editors.manager.ui.activities.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.editors.manager.R
import app.editors.manager.workspace.SmartSuggestion
import app.editors.manager.workspace.SmartSuggestionKind
import app.editors.manager.workspace.WorkspaceBrief
import app.editors.manager.workspace.WorkspaceToolId
import lib.compose.ui.theme.Accent
import lib.compose.ui.theme.colorTextSecondary
import lib.home.PinnedFolders
import lib.toolkit.base.managers.tools.LocalContentTools

internal data class SidebarState(
    val selectedTabId: Int = R.id.menu_item_home,
    val pinnedFolders: List<PinnedFolders.Folder> = emptyList(),
    val activeAiModel: String? = null,
    val brief: WorkspaceBrief = WorkspaceBrief(0, 0, 0, 0, null, 0, emptyList())
)

/**
 * Left collapsible sidebar: Workspace navigation across all 5 tabs, 1-tap document creation,
 * direct power tools (Vault, Templates, Global Search, Appearance) and Pinned Folders.
 */
@Composable
internal fun LeftWorkspaceDrawerContent(
    state: SidebarState,
    onSelectTab: (Int) -> Unit,
    onCreateDocument: (String) -> Unit,
    onCreateVoiceNote: () -> Unit,
    onLaunchTool: (WorkspaceToolId) -> Unit,
    onOpenFolder: (PinnedFolders.Folder) -> Unit
) {
    val isLight = MaterialTheme.colors.isLight
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colors.background,
        elevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Header
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text(
                    text = stringResource(R.string.workspace_left_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colors.onBackground
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.workspace_left_subtitle),
                    fontSize = 12.sp,
                    color = MaterialTheme.colors.colorTextSecondary
                )
            }

            Divider(modifier = Modifier.padding(vertical = 6.dp))

            SidebarSectionHeader(stringResource(R.string.workspace_section_places))
            val tabs = listOf(
                Triple(R.id.menu_item_home, R.string.fragment_home_title, R.drawable.ic_navigation_home),
                Triple(R.id.menu_item_on_device, R.string.fragment_on_device_title, R.drawable.ic_navigation_on_device),
                Triple(R.id.menu_item_tools, R.string.fragment_tools_title, R.drawable.ic_workspace_tools),
                Triple(R.id.menu_item_cloud, R.string.fragment_clouds_title, R.drawable.ic_navigation_clouds),
                Triple(R.id.menu_item_settings, R.string.settings_item_title, R.drawable.ic_navigation_settings)
            )
            tabs.forEach { (tabId, labelRes, iconRes) ->
                val active = state.selectedTabId == tabId
                DrawerNavRow(
                    icon = iconRes,
                    label = stringResource(labelRes),
                    selected = active,
                    accent = MaterialTheme.colors.primary,
                    onClick = { onSelectTab(tabId) }
                )
            }

            Divider(modifier = Modifier.padding(vertical = 6.dp))

            SidebarSectionHeader(stringResource(R.string.workspace_section_create))
            DrawerNavRow(
                icon = R.drawable.ic_action_type_document,
                label = stringResource(R.string.workspace_create_doc),
                accent = Accent.DOCS.color(isLight),
                onClick = { onCreateDocument(LocalContentTools.DOCX_EXTENSION) }
            )
            DrawerNavRow(
                icon = R.drawable.ic_action_type_spreadsheet,
                label = stringResource(R.string.workspace_create_sheet),
                accent = Accent.CELLS.color(isLight),
                onClick = { onCreateDocument(LocalContentTools.XLSX_EXTENSION) }
            )
            DrawerNavRow(
                icon = R.drawable.ic_action_type_presentation,
                label = stringResource(R.string.workspace_create_slide),
                accent = Accent.SLIDES.color(isLight),
                onClick = { onCreateDocument(LocalContentTools.PPTX_EXTENSION) }
            )
            DrawerNavRow(
                icon = R.drawable.ic_shortcut_dictate_front,
                label = stringResource(R.string.workspace_create_voice),
                accent = Accent.ASSISTANT.color(isLight),
                onClick = onCreateVoiceNote
            )
            DrawerNavRow(
                icon = R.drawable.ic_list_action_scan,
                label = stringResource(R.string.tool_scan_title),
                accent = Accent.PDF.color(isLight),
                onClick = { onLaunchTool(WorkspaceToolId.SCAN_CAMERA) }
            )

            Divider(modifier = Modifier.padding(vertical = 6.dp))

            SidebarSectionHeader(stringResource(R.string.workspace_section_power))
            DrawerNavRow(
                icon = R.drawable.ic_file_lock,
                label = stringResource(R.string.tool_vault_title),
                accent = Accent.CELLS.color(isLight),
                onClick = { onLaunchTool(WorkspaceToolId.VAULT) }
            )
            DrawerNavRow(
                icon = R.drawable.ic_shortcut_templates_front,
                label = stringResource(R.string.tool_templates_title),
                accent = Accent.DOCS.color(isLight),
                onClick = { onLaunchTool(WorkspaceToolId.TEMPLATES) }
            )
            DrawerNavRow(
                icon = R.drawable.ic_list_action_search,
                label = stringResource(R.string.tool_search_all_title),
                accent = Accent.ASSISTANT.color(isLight),
                onClick = { onLaunchTool(WorkspaceToolId.FULL_TEXT_SEARCH) }
            )
            DrawerNavRow(
                icon = R.drawable.ic_favorites_outline,
                label = stringResource(R.string.tool_appearance_title),
                accent = MaterialTheme.colors.primary,
                onClick = { onLaunchTool(WorkspaceToolId.APPEARANCE) }
            )

            if (state.pinnedFolders.isNotEmpty()) {
                Divider(modifier = Modifier.padding(vertical = 6.dp))
                SidebarSectionHeader(stringResource(R.string.workspace_section_folders))
                state.pinnedFolders.forEach { folder ->
                    DrawerNavRow(
                        icon = R.drawable.ic_type_folder,
                        label = folder.name,
                        accent = MaterialTheme.colors.primary,
                        onClick = { onOpenFolder(folder) }
                    )
                }
            }
        }
    }
}

/**
 * Right collapsible sidebar: 100% On-Device AI Copilot, workspace telemetry counters,
 * "Continue Reading" progress card, and context-aware 1-tap workflows.
 */
@Composable
internal fun RightAiCopilotDrawerContent(
    state: SidebarState,
    onOpenModels: () -> Unit,
    onDraftWithAi: () -> Unit,
    onPickFileToSummarize: () -> Unit,
    onPickFileToExtract: () -> Unit,
    onSuggestionClick: (SmartSuggestion) -> Unit,
    onContinuePdf: (String) -> Unit
) {
    val isLight = MaterialTheme.colors.isLight
    val aiAccent = Accent.ASSISTANT.color(isLight)
    val localGreen = if (isLight) Color(0xFF0B7A4B) else Color(0xFF4FD39B)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colors.background,
        elevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header + Model Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_workspace_copilot),
                        contentDescription = null,
                        tint = aiAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.workspace_right_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colors.onBackground
                    )
                }
                Text(
                    text = stringResource(R.string.workspace_right_models_btn),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = aiAccent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(aiAccent.copy(alpha = 0.12f))
                        .clickable(onClick = onOpenModels)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            // 100% On-device privacy & active model badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(localGreen.copy(alpha = 0.12f))
                    .clickable(onClick = onOpenModels)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(localGreen)
                )
                Text(
                    text = if (state.activeAiModel != null) {
                        stringResource(R.string.workspace_right_badge_ready, state.activeAiModel)
                    } else {
                        stringResource(R.string.workspace_right_badge_setup)
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = localGreen
                )
            }

            // Workspace Counters
            val brief = state.brief
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colors.onSurface.copy(alpha = if (isLight) 0.04f else 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.workspace_right_stats_title),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colors.colorTextSecondary
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatBadge(brief.pdfCount, stringResource(R.string.workspace_stat_pdf), Accent.PDF.color(isLight))
                        StatBadge(brief.documentCount, stringResource(R.string.workspace_stat_docs), Accent.DOCS.color(isLight))
                        StatBadge(brief.spreadsheetCount, stringResource(R.string.workspace_stat_sheets), Accent.CELLS.color(isLight))
                        StatBadge(brief.presentationCount, stringResource(R.string.workspace_stat_slides), Accent.SLIDES.color(isLight))
                    }
                }
            }

            // Continue Reading Card
            brief.continueReading?.let { reading ->
                val pdfColor = Accent.PDF.color(isLight)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = pdfColor.copy(alpha = 0.10f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onContinuePdf(reading.path) }
                ) {
                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.workspace_right_continue, reading.page, reading.pages),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = pdfColor
                        )
                        Text(
                            text = reading.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colors.onBackground
                        )
                        LinearProgressIndicator(
                            progress = (brief.continueReadingPercent / 100f).coerceIn(0.02f, 1f),
                            color = pdfColor,
                            backgroundColor = pdfColor.copy(alpha = 0.20f),
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }

            // Contextual Smart Suggestions
            if (brief.suggestions.isNotEmpty()) {
                SidebarSectionHeader(stringResource(R.string.workspace_right_suggestions))
                brief.suggestions.forEach { suggestion ->
                    SuggestionCard(suggestion = suggestion, onClick = { onSuggestionClick(suggestion) })
                }
            }

            Divider(modifier = Modifier.padding(vertical = 2.dp))

            // 1-Tap Offline AI Actions
            SidebarSectionHeader(stringResource(R.string.workspace_right_prompts))
            QuickAiActionCard(
                icon = R.drawable.ic_workspace_copilot,
                label = stringResource(R.string.workspace_prompt_draft),
                accent = aiAccent,
                onClick = onDraftWithAi
            )
            QuickAiActionCard(
                icon = R.drawable.ic_action_type_document,
                label = stringResource(R.string.workspace_prompt_analyze),
                accent = Accent.DOCS.color(isLight),
                onClick = onPickFileToSummarize
            )
            QuickAiActionCard(
                icon = R.drawable.ic_action_type_spreadsheet,
                label = stringResource(R.string.workspace_prompt_invoice),
                accent = Accent.CELLS.color(isLight),
                onClick = onPickFileToExtract
            )
        }
    }
}

@Composable
private fun SidebarSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        color = MaterialTheme.colors.colorTextSecondary
    )
}

@Composable
private fun DrawerNavRow(
    icon: Int,
    label: String,
    selected: Boolean = false,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (selected) accent else accent.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) accent else MaterialTheme.colors.onBackground
        )
    }
}

@Composable
private fun StatBadge(count: Int, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(text = count.toString(), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = color)
        Text(text = label, fontSize = 11.sp, color = MaterialTheme.colors.colorTextSecondary)
    }
}

@Composable
private fun SuggestionCard(suggestion: SmartSuggestion, onClick: () -> Unit) {
    val isLight = MaterialTheme.colors.isLight
    val (title, subtitle, icon, accent) = when (suggestion.kind) {
        SmartSuggestionKind.CONTINUE_PDF -> Quad(
            stringResource(R.string.suggest_continue_pdf_title, suggestion.page, suggestion.pages),
            suggestion.targetName,
            R.drawable.ic_type_pdf_row,
            Accent.PDF.color(isLight)
        )
        SmartSuggestionKind.EXTRACT_INVOICE -> Quad(
            stringResource(R.string.suggest_extract_invoice_title),
            suggestion.targetName,
            R.drawable.ic_workspace_copilot,
            Accent.ASSISTANT.color(isLight)
        )
        SmartSuggestionKind.SUMMARIZE_LAST -> Quad(
            stringResource(R.string.suggest_summarize_last_title),
            suggestion.targetName,
            R.drawable.ic_workspace_copilot,
            Accent.ASSISTANT.color(isLight)
        )
        SmartSuggestionKind.SIGN_CONTRACT -> Quad(
            stringResource(R.string.suggest_sign_contract_title),
            suggestion.targetName,
            R.drawable.ic_list_context_edit,
            Accent.PDF.color(isLight)
        )
        SmartSuggestionKind.SCAN_TO_PDF -> Quad(
            stringResource(R.string.suggest_scan_pdf_title),
            stringResource(R.string.suggest_scan_pdf_desc),
            R.drawable.ic_list_action_scan,
            Accent.DOCS.color(isLight)
        )
        SmartSuggestionKind.SEARCH_ALL -> Quad(
            stringResource(R.string.suggest_search_all_title),
            stringResource(R.string.suggest_search_all_desc),
            R.drawable.ic_list_action_search,
            Accent.CELLS.color(isLight)
        )
    }

    Surface(
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colors.onSurface.copy(alpha = if (isLight) 0.04f else 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colors.onBackground
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colors.colorTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAiActionCard(icon: Int, label: String, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colors.onBackground)
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
