package app.editors.manager.ui.fragments.main

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import app.editors.manager.R
import app.editors.manager.ui.activities.main.IMainActivity
import app.editors.manager.ui.activities.main.IncomingFileActivity
import app.editors.manager.workspace.ToolCategory
import app.editors.manager.workspace.WorkspaceLauncher
import app.editors.manager.workspace.WorkspaceTool
import app.editors.manager.workspace.WorkspaceToolId
import app.editors.manager.workspace.WorkspaceTools
import lib.compose.ui.theme.Accent
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.theme.colorTextSecondary
import lib.toolkit.base.ui.fragments.base.BaseFragment

/**
 * Center navigation tab ("Herramientas" / "Tools"): searchable hub of all 17 PDF Studio Pro,
 * Offline Local AI, Camera Scanner/OCR/Converter, and Encrypted Vault tools.
 */
class ToolsHubFragment : BaseFragment() {

    private var pendingAiTask: String? = "SUMMARIZE"

    private val pickPdfToEdit = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { IncomingFileActivity.show(requireContext(), it) }
    }

    private val pickPdfToClean = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { WorkspaceLauncher.cleanPdfFromUri(requireContext(), viewLifecycleOwner.lifecycleScope, it) }
    }

    private val pickFileForAi = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            WorkspaceLauncher.analyzeUriWithAi(requireContext(), viewLifecycleOwner.lifecycleScope, it, pendingAiTask)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext())

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? IMainActivity)?.apply {
            setAppBarStates(false)
            showNavigationButton(false)
            showActionButton(false)
            showAccount(false)
        }
        setActionBarTitle(getString(R.string.fragment_tools_title))

        (view as ComposeView).setContent {
            ManagerTheme {
                ToolsHubScreen(
                    onToolClick = { id ->
                        WorkspaceLauncher.launchDirectTool(
                            context = requireContext(),
                            mainActivity = activity as? IMainActivity,
                            id = id,
                            pickPdfForEdit = { pickPdfToEdit.launch(arrayOf("application/pdf")) },
                            pickPdfForClean = { pickPdfToClean.launch(arrayOf("application/pdf")) },
                            pickFileForAi = { task ->
                                pendingAiTask = task
                                pickFileForAi.launch(WorkspaceLauncher.DOCUMENT_MIMES)
                            }
                        )
                    }
                )
            }
        }
    }

    companion object {
        val TAG: String = ToolsHubFragment::class.java.simpleName
        fun newInstance(): ToolsHubFragment = ToolsHubFragment()
    }
}

@Composable
private fun ToolsHubScreen(onToolClick: (WorkspaceToolId) -> Unit) {
    val context = LocalContext.current
    val allTools = remember { WorkspaceTools.catalog() }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = selectedCategoryName?.let { name -> ToolCategory.entries.firstOrNull { it.name == name } }

    val filtered = remember(query, selectedCategory, context) {
        WorkspaceTools.filter(allTools, query, selectedCategory) { id ->
            WorkspaceLauncher.labels(context, id)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 164.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HubBanner()
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_list_action_search),
                            contentDescription = null,
                            tint = MaterialTheme.colors.colorTextSecondary
                        )
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_access_panel_close),
                                    contentDescription = null
                                )
                            }
                        }
                    } else null,
                    placeholder = { Text(stringResource(R.string.workspace_hub_search_hint)) }
                )
                CategoryFilterRow(
                    selected = selectedCategory,
                    onSelect = { category -> selectedCategoryName = category?.name }
                )
            }
        }

        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.workspace_hub_empty),
                        color = MaterialTheme.colors.colorTextSecondary,
                        style = MaterialTheme.typography.body1
                    )
                }
            }
        } else if (selectedCategory == null && query.isBlank()) {
            ToolCategory.entries.forEach { category ->
                val group = filtered.filter { it.category == category }
                if (group.isNotEmpty()) {
                    item(key = "header_${category.name}", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(categoryTitle(category)),
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colors.onBackground
                        )
                    }
                    items(group, key = { it.id.name }) { tool ->
                        ToolCard(tool = tool, onClick = { onToolClick(tool.id) })
                    }
                }
            }
        } else {
            items(filtered, key = { it.id.name }) { tool ->
                ToolCard(tool = tool, onClick = { onToolClick(tool.id) })
            }
        }
    }
}

@Composable
private fun HubBanner() {
    val isLight = MaterialTheme.colors.isLight
    val accent = Accent.ASSISTANT.color(isLight)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = if (isLight) 0.10f else 0.18f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_workspace_copilot),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.workspace_left_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colors.onBackground
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.workspace_hub_subtitle),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colors.colorTextSecondary
                )
            }
        }
    }
}

@Composable
private fun CategoryFilterRow(selected: ToolCategory?, onSelect: (ToolCategory?) -> Unit) {
    val items = listOf<ToolCategory?>(null) + ToolCategory.entries
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { category ->
            val isChosen = selected == category
            val color = if (category == null) MaterialTheme.colors.primary else categoryAccent(category).color(MaterialTheme.colors.isLight)
            val label = if (category == null) stringResource(R.string.workspace_cat_all) else stringResource(categoryTitle(category))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isChosen) color.copy(alpha = 0.20f) else MaterialTheme.colors.onSurface.copy(alpha = 0.06f))
                    .clickable { onSelect(category) }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isChosen) color else MaterialTheme.colors.onBackground
                )
            }
        }
    }
}

@Composable
private fun ToolCard(tool: WorkspaceTool, onClick: () -> Unit) {
    val context = LocalContext.current
    val isLight = MaterialTheme.colors.isLight
    val accentColor = categoryAccent(tool.category).color(isLight)
    val (title, subtitle) = WorkspaceLauncher.labels(context, tool.id)
    val badge = toolBadge(tool.id)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colors.onSurface.copy(alpha = if (isLight) 0.04f else 0.08f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(toolIcon(tool.id)),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (badge != null) {
                    Text(
                        text = badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colors.onBackground
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colors.colorTextSecondary
            )
        }
    }
}

private fun categoryTitle(category: ToolCategory): Int = when (category) {
    ToolCategory.PDF_STUDIO -> R.string.workspace_cat_pdf
    ToolCategory.LOCAL_AI -> R.string.workspace_cat_ai
    ToolCategory.SCAN_CONVERT -> R.string.workspace_cat_scan
    ToolCategory.SECURITY_WORKSPACE -> R.string.workspace_cat_security
}

private fun categoryAccent(category: ToolCategory): Accent = when (category) {
    ToolCategory.PDF_STUDIO -> Accent.PDF
    ToolCategory.LOCAL_AI -> Accent.ASSISTANT
    ToolCategory.SCAN_CONVERT -> Accent.DOCS
    ToolCategory.SECURITY_WORKSPACE -> Accent.CELLS
}

internal fun toolIcon(id: WorkspaceToolId): Int = when (id) {
    WorkspaceToolId.PDF_EDIT -> R.drawable.ic_type_pdf_row
    WorkspaceToolId.PDF_ORGANIZE -> R.drawable.ic_list_action_pdf_tools
    WorkspaceToolId.PDF_SIGN -> R.drawable.ic_list_context_edit
    WorkspaceToolId.PDF_UNLOCK -> R.drawable.ic_list_context_unlock
    WorkspaceToolId.PDF_CLEAN -> R.drawable.ic_check_circle

    WorkspaceToolId.AI_DRAFT -> R.drawable.ic_workspace_copilot
    WorkspaceToolId.AI_ANALYZE_DOC -> R.drawable.ic_workspace_copilot
    WorkspaceToolId.AI_EXTRACT_DATA -> R.drawable.ic_action_type_spreadsheet
    WorkspaceToolId.FULL_TEXT_SEARCH -> R.drawable.ic_list_action_search
    WorkspaceToolId.AI_MODELS -> R.drawable.ic_workspace_copilot

    WorkspaceToolId.SCAN_CAMERA -> R.drawable.ic_list_action_scan
    WorkspaceToolId.OCR_EXTRACT -> R.drawable.ic_list_action_ocr
    WorkspaceToolId.CONVERT_UNIVERSAL -> R.drawable.ic_list_action_convert
    WorkspaceToolId.VOICE_NOTE -> R.drawable.ic_shortcut_dictate_front

    WorkspaceToolId.VAULT -> R.drawable.ic_file_lock
    WorkspaceToolId.TEMPLATES -> R.drawable.ic_shortcut_templates_front
    WorkspaceToolId.APPEARANCE -> R.drawable.ic_favorites_outline
}

private fun toolBadge(id: WorkspaceToolId): String? = when (id) {
    WorkspaceToolId.PDF_EDIT -> "ADOBE PRO"
    WorkspaceToolId.PDF_SIGN -> "P12"
    WorkspaceToolId.AI_DRAFT, WorkspaceToolId.AI_ANALYZE_DOC, WorkspaceToolId.AI_EXTRACT_DATA -> "100% LOCAL"
    WorkspaceToolId.SCAN_CAMERA, WorkspaceToolId.OCR_EXTRACT -> "OCR"
    WorkspaceToolId.VAULT -> "AES"
    else -> null
}
