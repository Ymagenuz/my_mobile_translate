package com.ymagenuz.snipdotranslate.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.ymagenuz.snipdotranslate.R
import com.ymagenuz.snipdotranslate.core.ModelDetails
import com.ymagenuz.snipdotranslate.core.ModelHost
import com.ymagenuz.snipdotranslate.core.ModelOptions
import com.ymagenuz.snipdotranslate.core.PASSAGE_TOKENS
import com.ymagenuz.snipdotranslate.core.ProviderRouting
import com.ymagenuz.snipdotranslate.core.RECOMMENDED_ROUTING
import com.ymagenuz.snipdotranslate.core.WORD_LOOKUP_TOKENS
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Why a model's details aren't shown. */
enum class DetailsProblem { UNKNOWN_MODEL, FAILED }

private enum class ServedBy { RECOMMENDED, OWN_LIST, AUTOMATIC }

private enum class HostOrder { PRICE, FIRST_TEXT, SPEED, NAME }

// Shown until OpenRouter's own names have loaded.
private val KNOWN_NAMES = mapOf("morph/fp8" to "Morph", "particle-ai/us" to "Particle AI", "deepinfra/fp8" to "DeepInfra")

/** A cost in $, with enough digits to compare small ones. */
private fun money(amount: Double): String = when {
    amount <= 0 -> "$0"
    amount < 0.01 -> "$0.01"
    else -> String.format(Locale.US, "$%,.2f", amount)
}

/** A price per million tokens; three digits tell the cheap ones apart. */
private fun price(amount: Double): String = String.format(Locale.US, if (amount < 10) "$%,.3f" else "$%,.2f", amount)

private val ModelHost.lookupCost: Double get() = costPerThousand(WORD_LOOKUP_TOKENS)

/**
 * What OpenRouter says about [model], and which of its providers may serve it. OpenRouter passes
 * each request on to one of many, whose prices, speed and handling of the text differ.
 */
@Composable
fun ModelProviders(
    model: String,
    details: ModelDetails?,
    problem: DetailsProblem?,
    options: ModelOptions,
    onRouting: (ProviderRouting) -> Unit,
    onRetry: () -> Unit,
) {
    val routing = options.routing
    val hosts = details?.hosts.orEmpty()
    val allowed = if (routing.zdr) hosts.filter { it.keepsNoText } else hosts
    val recommended = RECOMMENDED_ROUTING[model]
    // "My own list" stays chosen while it's empty or happens to match the recommended one.
    var ownList by remember(model) { mutableStateOf(false) }
    var choosing by remember(model) { mutableStateOf(false) }
    var dropped by remember(model) { mutableStateOf(emptyList<String>()) }

    fun nameOf(slug: String) = hosts.firstOrNull { it.slug == slug }?.name ?: KNOWN_NAMES[slug] ?: slug
    fun choose(next: ProviderRouting) {
        dropped = emptyList()
        onRouting(next)
    }

    val servedBy = when {
        ownList -> ServedBy.OWN_LIST
        routing.order.isEmpty() -> ServedBy.AUTOMATIC
        routing.order == recommended?.order -> ServedBy.RECOMMENDED
        else -> ServedBy.OWN_LIST
    }

    ModelCard(details, problem, options, allowed, onRetry)

    SectionLabel(stringResource(R.string.providers_served_by))
    AppCard {
        Column(Modifier.selectableGroup()) {
            if (recommended != null) {
                ServedByRow(
                    stringResource(R.string.providers_recommended),
                    recommended.order.joinToString(stringResource(R.string.providers_separator), transform = ::nameOf),
                    servedBy == ServedBy.RECOMMENDED,
                ) {
                    ownList = false
                    choose(recommended)
                }
            }
            ServedByRow(stringResource(R.string.providers_own), stringResource(R.string.providers_own_hint), servedBy == ServedBy.OWN_LIST) {
                ownList = true
                choosing = true
            }
            ServedByRow(
                stringResource(R.string.providers_automatic),
                stringResource(R.string.providers_automatic_hint),
                servedBy == ServedBy.AUTOMATIC,
            ) {
                ownList = false
                choose(routing.withOrder(emptyList()))
            }
        }
        RowDivider()
        SettingRow(
            icon = AppIcons.EyeOff,
            title = stringResource(R.string.providers_private),
            badgeContainer = MaterialTheme.colorScheme.surfaceContainer,
            badgeContent = MaterialTheme.colorScheme.onSurfaceVariant,
            trailing = {
                Switch(
                    checked = routing.zdr,
                    onCheckedChange = { on ->
                        val leaving = if (on) routing.order.filter { slug -> hosts.any { it.slug == slug && !it.keepsNoText } } else emptyList()
                        choose(routing.copy(zdr = on).withOrder(routing.order - leaving.toSet()))
                        dropped = leaving
                    },
                )
            },
        )
    }

    if (servedBy != ServedBy.AUTOMATIC) {
        SectionLabel(stringResource(R.string.providers_order))
        AppCard(modifier = Modifier.fillMaxWidth()) {
            if (routing.order.isEmpty()) {
                Text(
                    stringResource(R.string.providers_order_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
                )
            }
            routing.order.forEachIndexed { index, slug ->
                OrderRow(
                    number = index + 1,
                    name = nameOf(slug),
                    host = hosts.firstOrNull { it.slug == slug },
                    gone = details != null,
                    onUp = { choose(routing.moved(slug, -1)) }.takeIf { index > 0 },
                    onDown = { choose(routing.moved(slug, 1)) }.takeIf { index < routing.order.lastIndex },
                    onRemove = {
                        // Taking one out of the recommended list makes it one's own.
                        ownList = true
                        choose(routing.toggled(slug))
                    },
                )
            }
            PillButton(
                stringResource(R.string.providers_choose),
                { choosing = true },
                icon = AppIcons.Search,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
            if (routing.order.isNotEmpty()) {
                RowDivider()
                SettingRow(
                    icon = AppIcons.Swap,
                    title = stringResource(R.string.providers_fallback),
                    badgeContainer = MaterialTheme.colorScheme.surfaceContainer,
                    badgeContent = MaterialTheme.colorScheme.onSurfaceVariant,
                    trailing = {
                        Switch(checked = routing.allowFallbacks, onCheckedChange = { choose(routing.copy(allowFallbacks = it)) })
                    },
                )
            }
        }
    }

    RoutingNote(routing, hosts, allowed, dropped, ::nameOf)

    if (choosing) {
        HostDialog(
            hosts = allowed,
            loaded = details != null,
            routing = routing,
            onToggle = {
                ownList = true
                choose(routing.toggled(it))
            },
            onDismiss = { choosing = false },
        )
    }
}

/** The model's name, release date, abilities and about what it costs. */
@Composable
private fun ModelCard(
    details: ModelDetails?,
    problem: DetailsProblem?,
    options: ModelOptions,
    allowed: List<ModelHost>,
    onRetry: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(16.dp)) {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            if (details == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (problem == null) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        stringResource(
                            when (problem) {
                                null -> R.string.model_loading
                                DetailsProblem.UNKNOWN_MODEL -> R.string.model_unknown
                                DetailsProblem.FAILED -> R.string.model_failed
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }
                if (problem == DetailsProblem.FAILED) {
                    PillButton(stringResource(R.string.action_try_again), onRetry, icon = AppIcons.Retry, modifier = Modifier.padding(top = 6.dp))
                }
                return@Column
            }
            Text(details.name, style = MaterialTheme.typography.titleMedium)
            details.released?.let {
                val date = DateTimeFormatter.ofPattern(stringResource(R.string.model_date_format), LocalConfiguration.current.locales[0]).format(it)
                Text(stringResource(R.string.model_released, date), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            val abilities = listOfNotNull(
                stringResource(if (details.readsImages) R.string.model_images else R.string.model_text_only),
                when {
                    details.thinks == null -> null
                    !details.thinks -> stringResource(R.string.model_thinking_never)
                    details.canSkipThinking -> stringResource(R.string.model_thinking_optional)
                    else -> stringResource(R.string.model_thinking_always)
                },
            )
            Text(abilities.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = muted)
            val cost = costText(details, options, allowed)
            if (cost.isNotEmpty()) Text(cost, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun costText(details: ModelDetails, options: ModelOptions, allowed: List<ModelHost>): String {
    val chosen = options.routing.order.mapNotNull { slug -> details.hosts.firstOrNull { it.slug == slug } }
    val text = if (chosen.isNotEmpty()) {
        val first = chosen.first()
        val highest = money(chosen.maxOf { it.lookupCost })
        stringResource(R.string.model_cost, money(first.lookupCost), money(first.costPerThousand(PASSAGE_TOKENS)), first.name) +
            if (highest == money(first.lookupCost)) "" else stringResource(R.string.model_cost_up_to, highest)
    } else {
        if (allowed.isEmpty()) return ""
        val lowest = money(allowed.minOf { it.lookupCost })
        val highest = money(allowed.maxOf { it.lookupCost })
        if (lowest == highest) {
            stringResource(R.string.model_cost_same, lowest)
        } else {
            stringResource(R.string.model_cost_range, lowest, highest)
        }
    }
    val thinks = details.thinks == true && !(options.disableThinking && details.canSkipThinking)
    return if (thinks) text + stringResource(R.string.model_cost_thinking) else text
}

@Composable
private fun ServedByRow(title: String, hint: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun OrderRow(
    number: Int,
    name: String,
    host: ModelHost?,
    gone: Boolean,
    onUp: (() -> Unit)?,
    onDown: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 6.dp)) {
        Text(
            number.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            when {
                host != null -> Text(
                    stringResource(R.string.providers_cost, money(host.lookupCost)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                gone -> Text(
                    stringResource(R.string.providers_gone),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        OrderButton(AppIcons.ArrowUp, stringResource(R.string.providers_up, name), onUp)
        OrderButton(AppIcons.ArrowDown, stringResource(R.string.providers_down, name), onDown)
        OrderButton(AppIcons.Close, stringResource(R.string.providers_remove, name), onRemove)
    }
}

@Composable
private fun OrderButton(icon: ImageVector, label: String, onClick: (() -> Unit)?) {
    IconButton(onClick = onClick ?: {}, enabled = onClick != null, modifier = Modifier.size(44.dp)) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}

/** What the choice means for the text, or what's wrong with it. */
@Composable
private fun RoutingNote(
    routing: ProviderRouting,
    hosts: List<ModelHost>,
    allowed: List<ModelHost>,
    dropped: List<String>,
    nameOf: (String) -> String,
) {
    val separator = stringResource(R.string.providers_separator)
    val keepers = routing.order.filter { slug -> hosts.any { it.slug == slug && !it.keepsNoText } }
    val nonePrivate = routing.zdr && hosts.isNotEmpty() && allowed.isEmpty()
    val text = when {
        nonePrivate -> stringResource(R.string.providers_note_none_private)
        dropped.isNotEmpty() -> stringResource(R.string.providers_note_dropped, dropped.joinToString(separator, transform = nameOf))
        routing.order.isEmpty() ->
            stringResource(if (routing.zdr) R.string.providers_note_automatic_private else R.string.providers_note_automatic)
        keepers.isNotEmpty() -> stringResource(R.string.providers_note_keeps_text, keepers.joinToString(separator, transform = nameOf))
        !routing.allowFallbacks -> stringResource(R.string.providers_note_no_fallback)
        routing.zdr -> stringResource(R.string.providers_note_fallback_private)
        else -> stringResource(R.string.providers_note_fallback)
    }
    FinePrint(
        text,
        Modifier.padding(horizontal = 4.dp),
        if (nonePrivate) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Every provider of the model, to tick; the ticked ones join the end of the list. */
@Composable
private fun HostDialog(hosts: List<ModelHost>, loaded: Boolean, routing: ProviderRouting, onToggle: (String) -> Unit, onDismiss: () -> Unit) {
    var order by remember { mutableStateOf(HostOrder.PRICE) }
    val timed = hosts.any { it.firstTextSeconds != null || it.tokensPerSecond != null }
    val sorted = remember(hosts, order) {
        val byName = hosts.sortedBy { it.name.lowercase() }
        when (order) {
            HostOrder.NAME -> byName
            HostOrder.PRICE -> byName.sortedBy { it.lookupCost }
            HostOrder.FIRST_TEXT -> byName.sortedBy { it.firstTextSeconds ?: Double.MAX_VALUE }
            HostOrder.SPEED -> byName.sortedByDescending { it.tokensPerSecond ?: -1.0 }
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(order) { list.scrollToItem(0) }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DarkBarIcons(!isSystemInDarkTheme())
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                ScreenTopBar(stringResource(R.string.providers_choose), onDismiss, stringResource(R.string.action_back))
                if (hosts.isEmpty()) {
                    Text(
                        stringResource(if (loaded) R.string.providers_none else R.string.providers_not_loaded),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(16.dp),
                    )
                } else {
                    Text(
                        stringResource(R.string.providers_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        // Speeds come only with an API key.
                        HostOrder.entries.filter { timed || (it != HostOrder.FIRST_TEXT && it != HostOrder.SPEED) }.forEach { choice ->
                            FilterChip(
                                selected = order == choice,
                                onClick = { order = choice },
                                label = {
                                    Text(
                                        stringResource(
                                            when (choice) {
                                                HostOrder.PRICE -> R.string.providers_sort_price
                                                HostOrder.FIRST_TEXT -> R.string.providers_sort_first_text
                                                HostOrder.SPEED -> R.string.providers_sort_speed
                                                HostOrder.NAME -> R.string.providers_sort_name
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    LazyColumn(state = list, modifier = Modifier.weight(1f)) {
                        items(sorted, key = { it.slug }) { host -> HostRow(host, host.slug in routing.order) { onToggle(host.slug) } }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.providers_done, routing.order.size)) }
            }
        }
    }
}

/** A dialog's own window draws the system bars' icons white unless told otherwise. */
@Composable
private fun DarkBarIcons(dark: Boolean) {
    val view = LocalView.current
    LaunchedEffect(view, dark) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

@Composable
private fun HostRow(host: ModelHost, ticked: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = ticked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Checkbox(checked = ticked, onCheckedChange = null)
        Column(modifier = Modifier.weight(1f)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(host.name, style = MaterialTheme.typography.titleMedium)
                if (host.discount >= 0.01) Tag(stringResource(R.string.providers_tag_discount, Math.round(host.discount * 100).toInt()))
                if (host.lowPrecision) Tag(stringResource(R.string.providers_tag_low_precision))
                if (!host.keepsNoText) Tag(stringResource(R.string.providers_tag_keeps_text))
            }
            val figures = listOfNotNull(
                stringResource(R.string.providers_cost, money(host.lookupCost)),
                host.firstTextSeconds?.let { stringResource(R.string.providers_first_text, String.format(Locale.US, "%.2f", it)) },
                host.tokensPerSecond?.let { stringResource(R.string.providers_speed, String.format(Locale.US, "%.0f", it)) },
            )
            Text(figures.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.providers_prices, price(host.inputPrice), price(host.outputPrice)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
