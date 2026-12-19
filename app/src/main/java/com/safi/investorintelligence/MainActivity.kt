package com.safi.investorintelligence

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val BrandNavy = Color(0xFF142B4A)
private val BrandBlue = Color(0xFF3478D4)
private val BrandRed = Color(0xFFE34B5B)
private val MutedText = Color(0xFF7D899A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { InvestorIntelligenceApp() }
    }
}

@Composable
private fun InvestorIntelligenceApp() {
    val context = LocalContext.current
    val repository = remember { SupabaseRepository(context) }
    var darkMode by remember { mutableStateOf(false) }
    var configured by remember { mutableStateOf(repository.settings().isValid) }
    var signedIn by remember { mutableStateOf(repository.session() != null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val scheme = if (darkMode) {
        darkColorScheme(
            primary = Color(0xFF83B5FF),
            secondary = Color(0xFFFF8290),
            background = Color(0xFF101722),
            surface = Color(0xFF192434),
            onBackground = Color(0xFFF4F7FC),
            onSurface = Color(0xFFF4F7FC)
        )
    } else {
        lightColorScheme(
            primary = BrandBlue,
            secondary = BrandRed,
            background = Color(0xFFF4F6FA),
            surface = Color.White,
            onBackground = BrandNavy,
            onSurface = BrandNavy
        )
    }

    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                !configured -> SetupScreen(
                    busy = busy,
                    error = error,
                    onSave = { url, key ->
                        repository.saveSettings(url, key)
                        configured = repository.settings().isValid
                        error = ""
                        info = "Supabase connection details saved on this device."
                    }
                )
                !signedIn -> LoginScreen(
                    busy = busy,
                    error = error,
                    onLogin = { email, password ->
                        scope.launch {
                            busy = true
                            error = ""
                            try {
                                repository.signIn(email, password)
                                signedIn = true
                                info = "Welcome back."
                            } catch (e: Exception) {
                                error = e.message ?: "Login failed. Please try again."
                            } finally { busy = false }
                        }
                    },
                    onEditConnection = {
                        repository.clearSettings()
                        configured = false
                        error = ""
                    }
                )
                else -> MainWorkspace(
                    repository = repository,
                    selectedTab = selectedTab,
                    onTabChange = { selectedTab = it },
                    darkMode = darkMode,
                    onThemeChange = { darkMode = !darkMode },
                    onSignOut = {
                        repository.signOut()
                        signedIn = false
                        selectedTab = 0
                    },
                    onError = { error = it },
                    onInfo = { info = it },
                    externalBusy = busy,
                    setExternalBusy = { busy = it }
                )
            }
            if (error.isNotBlank() && configured && signedIn) {
                AlertDialog(
                    onDismissRequest = { error = "" },
                    title = { Text("Something went wrong") },
                    text = { Text(error) },
                    confirmButton = { TextButton(onClick = { error = "" }) { Text("OK") } }
                )
            }
            if (info.isNotBlank()) {
                AlertDialog(
                    onDismissRequest = { info = "" },
                    title = { Text("Investor Intelligence AI") },
                    text = { Text(info) },
                    confirmButton = { TextButton(onClick = { info = "" }) { Text("OK") } }
                )
            }
        }
    }
}

@Composable
private fun SetupScreen(
    busy: Boolean,
    error: String,
    onSave: (String, String) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        BrandMark()
        Spacer(Modifier.height(22.dp))
        Text("Connect your workspace", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        Text("Enter the Supabase Project URL and Publishable key. These are public client configuration values; never enter a service-role key here.", color = MutedText, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Supabase Project URL") }, placeholder = { Text("https://your-project.supabase.co") }, singleLine = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("Publishable key / anon public key") }, singleLine = true)
        if (error.isNotBlank()) Text(error, color = BrandRed, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { onSave(url.trim(), key.trim()) },
            enabled = !busy && url.startsWith("https://") && key.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Save connection") }
    }
}

@Composable
private fun LoginScreen(
    busy: Boolean,
    error: String,
    onLogin: (String, String) -> Unit,
    onEditConnection: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        BrandMark()
        Spacer(Modifier.height(26.dp))
        Text("Welcome back", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text("Sign in to your private investor workspace.", color = MutedText, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email address") }, singleLine = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
        if (error.isNotBlank()) Text(error, color = BrandRed, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(18.dp))
        Button(onClick = { onLogin(email, password) }, enabled = !busy && email.contains("@") && password.isNotBlank(), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White) else Text("Sign in securely")
        }
        TextButton(onClick = onEditConnection, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Change Supabase connection") }
        Text("New account registration is intentionally disabled. Use your existing private account.", color = MutedText, fontSize = 11.sp)
    }
}

@Composable
private fun BrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(Modifier.size(48.dp), shape = RoundedCornerShape(15.dp), color = BrandNavy) {
            Icon(Icons.Default.Business, contentDescription = null, tint = Color.White, modifier = Modifier.padding(12.dp))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text("INVESTOR", color = BrandBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text("INTELLIGENCE AI", color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MainWorkspace(
    repository: SupabaseRepository,
    selectedTab: Int,
    onTabChange: (Int) -> Unit,
    darkMode: Boolean,
    onThemeChange: () -> Unit,
    onSignOut: () -> Unit,
    onError: (String) -> Unit,
    onInfo: (String) -> Unit,
    externalBusy: Boolean,
    setExternalBusy: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var counts by remember { mutableStateOf(JSONObject()) }
    var leads by remember { mutableStateOf(JSONArray()) }
    var projects by remember { mutableStateOf(JSONArray()) }
    var followups by remember { mutableStateOf(JSONArray()) }
    var loading by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }

    fun refresh() {
        scope.launch {
            loading = true
            try {
                counts = repository.dashboardCounts()
                leads = repository.getLeads()
                projects = repository.getProjects()
                followups = repository.getFollowups()
            } catch (e: Exception) {
                onError(e.message ?: "Unable to load workspace data.")
            } finally { loading = false }
        }
    }
    LaunchedEffect(refreshKey) { refresh() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                val nav = listOf(
                    Triple("Home", Icons.Default.Home, 0),
                    Triple("Discover", Icons.Default.AutoAwesome, 1),
                    Triple("Leads", Icons.Default.Groups, 2),
                    Triple("Projects", Icons.Default.Business, 3),
                    Triple("Follow-ups", Icons.Default.Event, 4),
                    Triple("Settings", Icons.Default.Settings, 5)
                )
                nav.forEach { item ->
                    NavigationBarItem(
                        selected = selectedTab == item.third,
                        onClick = { onTabChange(item.third) },
                        icon = { Icon(item.second, contentDescription = item.first) },
                        label = { Text(item.first, fontSize = 9.sp) }
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> HomeScreen(
                padding, counts, leads, projects, followups, loading, darkMode,
                onThemeChange, onRefresh = { refreshKey++ },
                onLeads = { onTabChange(2) }, onProjects = { onTabChange(3) },
                onFollowups = { onTabChange(4) }
            )
            1 -> DiscoverScreen(
                padding = padding,
                repository = repository,
                busy = externalBusy,
                setBusy = setExternalBusy,
                onError = onError,
                onInfo = onInfo,
                onLeads = { onTabChange(2) },
                onRefresh = { refreshKey++ }
            )
            2 -> LeadsScreen(
                padding, leads, repository, loading, externalBusy, setExternalBusy,
                onError, onInfo, onRefresh = { refreshKey++ }
            )
            3 -> ProjectsScreen(
                padding, projects, repository, loading, externalBusy, setExternalBusy,
                onError, onRefresh = { refreshKey++ }
            )
            4 -> FollowupsScreen(
                padding, followups, repository, loading, externalBusy, setExternalBusy,
                onError, onRefresh = { refreshKey++ }
            )
            else -> SettingsScreen(padding, darkMode, onThemeChange, onSignOut)
        }
    }
}

@Composable
private fun HomeScreen(
    padding: PaddingValues,
    counts: JSONObject,
    leads: JSONArray,
    projects: JSONArray,
    followups: JSONArray,
    loading: Boolean,
    darkMode: Boolean,
    onThemeChange: () -> Unit,
    onRefresh: () -> Unit,
    onLeads: () -> Unit,
    onProjects: () -> Unit,
    onFollowups: () -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("INVESTOR INTELLIGENCE", color = BrandBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    Text("Your workspace", color = MaterialTheme.colorScheme.onBackground, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("Islamabad property investor pipeline", color = MutedText, fontSize = 12.sp)
                }
                IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
                IconButton(onClick = onThemeChange) { Icon(if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode, contentDescription = "Toggle theme") }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = BrandNavy), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(21.dp)) {
                    Text("PRIVATE INVESTOR WORKSPACE", color = Color(0xFFB9D3F5), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Build relationships.\nQualify opportunities.", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Organize leads, projects and follow-ups in one secure place.", color = Color(0xFFD5E2F3), fontSize = 12.sp)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pipeline overview", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("Total leads", counts.optInt("leads").toString(), BrandBlue, Modifier.weight(1f))
                Metric("Qualified", counts.optInt("qualified").toString(), BrandRed, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("Follow-ups", counts.optInt("followups").toString(), Color(0xFF239B83), Modifier.weight(1f))
                Metric("Projects", counts.optInt("projects").toString(), Color(0xFF8B70C9), Modifier.weight(1f))
            }
        }
        item {
            Text("Workspace shortcuts", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Shortcut("Manage leads", "Review prospects", Icons.Default.Groups, onLeads, Modifier.weight(1f))
                Shortcut("Projects", "Property pipeline", Icons.Default.Business, onProjects, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Shortcut("Follow-up schedule", "Keep conversations moving", Icons.Default.Event, onFollowups, Modifier.fillMaxWidth())
        }
        item {
            Text("Recent leads", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            if (leads.length() == 0) {
                EmptyCard("No leads saved yet", "Add a lead from the Leads tab to start building your pipeline.")
            }
        }
        items((0 until minOf(leads.length(), 3)).map { leads.optJSONObject(it) ?: JSONObject() }) { lead ->
            LeadRow(lead, onClick = onLeads)
        }
        item {
            Text("Active projects", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            if (projects.length() == 0) EmptyCard("No projects yet", "Add your first property or investment project.")
        }
        items((0 until minOf(projects.length(), 2)).map { projects.optJSONObject(it) ?: JSONObject() }) { project ->
            SimpleRow(project.optString("name"), project.optString("location"), Icons.Default.Business)
        }
        item {
            Text("Upcoming follow-ups", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            if (followups.length() == 0) EmptyCard("No follow-ups pending", "Create a reminder so important investor conversations do not get missed.")
        }
        items((0 until minOf(followups.length(), 2)).map { followups.optJSONObject(it) ?: JSONObject() }) { item ->
            SimpleRow(item.optString("title"), item.optString("due_at").ifBlank { "No due date set" }, Icons.Default.Event)
        }
    }
}

@Composable
private fun Metric(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(15.dp)) {
            Text(label, color = MutedText, fontSize = 11.sp)
            Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Workspace", color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Shortcut(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.size(40.dp), shape = RoundedCornerShape(12.dp), color = BrandBlue.copy(alpha = 0.10f)) {
                Icon(icon, null, tint = BrandBlue, modifier = Modifier.padding(10.dp))
            }
            Column(Modifier.padding(start = 11.dp).weight(1f)) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = MutedText, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun DiscoverScreen(
    padding: PaddingValues,
    repository: SupabaseRepository,
    busy: Boolean,
    setBusy: (Boolean) -> Unit,
    onError: (String) -> Unit,
    onInfo: (String) -> Unit,
    onLeads: () -> Unit,
    onRefresh: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var investorType by remember { mutableStateOf("Direct property buyers: personal-use home buyers AND property-purchase investors; exclude dealers, brokers, agents, builders and developers") }
    var geography by remember { mutableStateOf("Islamabad, Pakistan; overseas Pakistanis") }
    var budget by remember { mutableStateOf("All budgets; only use a budget if the buyer publicly states it") }
    var opportunity by remember { mutableStateOf("Islamabad houses, apartments and plots for personal use or direct property investment; focus on explicit buyer requests and purchase intent") }
    var sectors by remember { mutableStateOf("Buyer-intent sources: public property wanted ads, buyer requirements, public purchase inquiries, public forums and indexed posts; exclude property-selling professionals") }
    var extraCriteria by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<JSONObject?>(null) }

    val brief = remember(investorType, geography, budget, opportunity, sectors, extraCriteria) {
        buildString {
            append("Prospect type: ").append(investorType.trim()).append(". ")
            append("Geography: ").append(geography.trim()).append(". ")
            append("Budget: ").append(budget.trim()).append(". ")
            append("Relevant opportunity: ").append(opportunity.trim()).append(". ")
            append("Relevant sectors: ").append(sectors.trim()).append(". ")
            if (extraCriteria.isNotBlank()) append("Additional requirements: ").append(extraCriteria.trim()).append(". ")
            append("Find END BUYERS only: people seeking to purchase property for their own use or as a direct investment. Exclude dealers, brokers, agents, builders and developers. Require an explicit public buying signal; do not infer intent from profession, wealth, nationality or location. Return source-backed evidence and original URLs. Only include contact details intentionally published for business contact; never expose private or hidden contact data. Do not invent names or contacts.")
        }
    }

    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
        Text("Smart prospect discovery", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 18.dp))
        Text("Search live public webpages against your target criteria.", color = MutedText, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            item { FormField(investorType, { investorType = it }, "Who should we find?") }
            item { FormField(geography, { geography = it }, "Target location / country") }
            item { FormField(budget, { budget = it }, "Investment budget (optional)") }
            item { FormField(opportunity, { opportunity = it }, "What are you offering?") }
            item { FormField(sectors, { sectors = it }, "Relevant business sectors") }
            item { FormField(extraCriteria, { extraCriteria = it }, "Extra requirements (optional)", singleLine = false) }
            item {
                Text("Your targeting brief", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text(brief, color = MutedText, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            setBusy(true)
                            result = null
                            try { result = repository.discoverInvestors(brief) }
                            catch (e: Exception) { onError(e.message ?: "Live research failed. Check Edge Function deployment and API secrets.") }
                            finally { setBusy(false) }
                        }
                    },
                    enabled = !busy && investorType.isNotBlank() && geography.isNotBlank() && opportunity.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(13.dp)
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.size(7.dp)); Text("Search public web now") }
                }
            }
            result?.let { data ->
                item {
                    Text("Live public-web results", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Text((data.optJSONArray("web_results")?.length() ?: 0).toString() + " source pages found · " + data.optString("searched_at").take(10), color = MutedText, fontSize = 11.sp)
                    EmptyCard("Target profile", data.optString("target_profile", "No profile summary returned."))
                }
                val webResults = data.optJSONArray("web_results") ?: JSONArray()
                items((0 until webResults.length()).map { webResults.optJSONObject(it) ?: JSONObject() }) { source ->
                    val sourceUrl = source.optString("url")
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(source.optString("title", "Public source"), color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(source.optString("domain"), color = BrandBlue, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                            if (source.optString("snippet").isNotBlank()) {
                                Text(source.optString("snippet"), color = MutedText, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp))
                            }
                            Text("Search: " + source.optString("matched_query"), color = MutedText, fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                            TextButton(
                                onClick = { runCatching { uriHandler.openUri(sourceUrl) }.onFailure { onError("Could not open this source link.") } },
                                enabled = sourceUrl.startsWith("https://") || sourceUrl.startsWith("http://")
                            ) { Text("Open original source page", fontSize = 11.sp) }
                        }
                    }
                }
                val queries = data.optJSONArray("search_queries") ?: JSONArray()
                if (queries.length() > 0) {
                    item { Text("Search phrases used", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground) }
                    items((0 until queries.length()).map { queries.optString(it) }) { searchTerm ->
                        Text("• " + searchTerm, color = MutedText, fontSize = 11.sp)
                    }
                }
                val checklist = data.optJSONArray("verification_checklist") ?: JSONArray()
                if (checklist.length() > 0) {
                    item { Text("Verify before saving", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                    items((0 until checklist.length()).map { checklist.optString(it) }) { check ->
                        Text("• " + check, color = MutedText, fontSize = 11.sp)
                    }
                }
                val redFlags = data.optJSONArray("red_flags") ?: JSONArray()
                if (redFlags.length() > 0) {
                    item { Text("Do not qualify when", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                    items((0 until redFlags.length()).map { redFlags.optString(it) }) { flag ->
                        Text("• " + flag, color = BrandRed, fontSize = 11.sp)
                    }
                }
                item {
                    Text("Important: these are public webpages, not verified investors. A result does not prove wealth or willingness to invest. Confirm identity, current role and business relevance yourself. Save only business contact details explicitly published for professional use or shared with permission.", color = MutedText, fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp))
                    OutlinedButton(onClick = onLeads, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text("Save a verified prospect in Leads")
                    }
                }
            }
        }
    }
}

@Composable
private fun LeadsScreen(
    padding: PaddingValues,
    leads: JSONArray,
    repository: SupabaseRepository,
    loading: Boolean,
    busy: Boolean,
    setBusy: (Boolean) -> Unit,
    onError: (String) -> Unit,
    onInfo: (String) -> Unit,
    onRefresh: () -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    var selectedLead by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Investor leads", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text("${leads.length()} saved prospects", color = MutedText, fontSize = 12.sp)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
            Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.size(5.dp)); Text("Add")
            }
        }
        if (loading) LinearLoading()
        if (leads.length() == 0) EmptyCard("Your lead list is empty", "Add a prospect using publicly offered business contact information, a direct enquiry or a referral.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items((0 until leads.length()).map { leads.optJSONObject(it) ?: JSONObject() }) { lead ->
                LeadRow(lead) { selectedLead = lead }
            }
        }
    }
    if (showAdd) {
        LeadFormDialog(
            onDismiss = { showAdd = false },
            onSave = { lead ->
                scope.launch {
                    setBusy(true)
                    try {
                        repository.addLead(lead)
                        showAdd = false
                        onInfo("Lead saved successfully.")
                        onRefresh()
                    } catch (e: Exception) { onError(e.message ?: "Could not save lead.") }
                    finally { setBusy(false) }
                }
            },
            busy = busy
        )
    }
    selectedLead?.let { lead ->
        LeadDetailDialog(
            lead = lead,
            repository = repository,
            busy = busy,
            setBusy = setBusy,
            onDismiss = { selectedLead = null },
            onError = onError,
            onInfo = { message -> onInfo(message); onRefresh() }
        )
    }
}

@Composable
private fun LeadRow(lead: JSONObject, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.size(42.dp), shape = CircleShape, color = BrandBlue.copy(alpha = 0.11f)) {
                Icon(Icons.Default.Groups, null, tint = BrandBlue, modifier = Modifier.padding(10.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(lead.optString("full_name", "Unnamed lead"), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(listOf(lead.optString("role"), lead.optString("organization")).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { lead.optString("country") }, color = MutedText, fontSize = 11.sp)
                Text("Status: ${lead.optString("status", "new")}", color = MutedText, fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(lead.optInt("score").toString(), color = if (lead.optInt("score") >= 70) Color(0xFF239B83) else BrandBlue, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("AI score", color = MutedText, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun LeadFormDialog(onDismiss: () -> Unit, onSave: (JSONObject) -> Unit, busy: Boolean) {
    var name by remember { mutableStateOf("") }
    var organization by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var profile by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add investor lead") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(470.dp)) {
                item { FormField(name, { name = it }, "Full name *") }
                item { FormField(organization, { organization = it }, "Organization / company") }
                item { FormField(role, { role = it }, "Professional role") }
                item { FormField(email, { email = it }, "Business email (optional)") }
                item { FormField(phone, { phone = it }, "Public business phone (optional)") }
                item { FormField(country, { country = it }, "Country / city") }
                item { FormField(profile, { profile = it }, "Public profile or source URL") }
                item { FormField(notes, { notes = it }, "Evidence and notes", singleLine = false) }
                item { Text("Only enter contact details that are publicly offered for business use or shared with permission.", color = MutedText, fontSize = 10.sp) }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(JSONObject()
                    .put("full_name", name.trim())
                    .put("organization", organization.trim())
                    .put("role", role.trim())
                    .put("email", email.trim())
                    .put("phone", phone.trim())
                    .put("country", country.trim())
                    .put("profile_url", profile.trim())
                    .put("notes", notes.trim())
                    .put("status", "new")
                    .put("score", 0))
            }, enabled = name.isNotBlank() && !busy) { Text(if (busy) "Saving…" else "Save lead") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun LeadDetailDialog(
    lead: JSONObject,
    repository: SupabaseRepository,
    busy: Boolean,
    setBusy: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
    onInfo: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var assessment by remember { mutableStateOf<JSONObject?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(lead.optString("full_name", "Lead details")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                DetailLine("Organization", lead.optString("organization"))
                DetailLine("Role", lead.optString("role"))
                DetailLine("Email", lead.optString("email"))
                DetailLine("Phone", lead.optString("phone"))
                DetailLine("Location", lead.optString("country"))
                DetailLine("Source", lead.optString("profile_url"))
                DetailLine("Notes", lead.optString("notes"))
                Divider()
                Text("Current AI score: ${lead.optInt("score")}/100", fontWeight = FontWeight.Bold)
                Text(lead.optString("score_reason"), color = MutedText, fontSize = 12.sp)
                assessment?.let {
                    Text("New assessment: ${it.optInt("score")}/100 · ${it.optString("confidence")} confidence", color = BrandBlue, fontWeight = FontWeight.Bold)
                    Text(it.optString("rationale"), fontSize = 12.sp)
                    Text("Missing information: " + (it.optJSONArray("missing_information")?.join(", ") ?: "Not specified"), fontSize = 11.sp)
                }
                Text("AI scoring is a research aid based only on the evidence entered. It does not verify wealth or investment intent.", color = MutedText, fontSize = 10.sp)
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        setBusy(true)
                        try {
                            val result = repository.qualifyLead(lead)
                            repository.saveLeadAssessment(lead.getString("id"), result)
                            assessment = result
                            onInfo("AI assessment saved. Refresh the leads list to see the updated score.")
                        } catch (e: Exception) { onError(e.message ?: "AI qualification failed. Check Edge Function setup.") }
                        finally { setBusy(false) }
                    }
                }
            ) { Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.size(5.dp)); Text(if (busy) "Analysing…" else "Qualify with AI") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun ProjectsScreen(
    padding: PaddingValues,
    projects: JSONArray,
    repository: SupabaseRepository,
    loading: Boolean,
    busy: Boolean,
    setBusy: (Boolean) -> Unit,
    onError: (String) -> Unit,
    onRefresh: () -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Property projects", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text("${projects.length()} projects in your workspace", color = MutedText, fontSize = 12.sp)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, null) }
            Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.Add, null); Text("Add") }
        }
        if (loading) LinearLoading()
        if (projects.length() == 0) EmptyCard("No property projects", "Create a project to track its location, property type and investment terms.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items((0 until projects.length()).map { projects.optJSONObject(it) ?: JSONObject() }) { project ->
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(project.optString("name", "Project"), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(listOf(project.optString("property_type"), project.optString("location")).filter { it.isNotBlank() }.joinToString(" • "), color = MutedText, fontSize = 11.sp)
                        if (project.optString("description").isNotBlank()) Text(project.optString("description"), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        Text("Status: ${project.optString("status", "active")}", color = BrandBlue, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp))
                    }
                }
            }
        }
    }
    if (showAdd) ProjectFormDialog(
        busy = busy,
        onDismiss = { showAdd = false },
        onSave = { project ->
            scope.launch {
                setBusy(true)
                try { repository.addProject(project); showAdd = false; onRefresh() }
                catch (e: Exception) { onError(e.message ?: "Could not save project.") }
                finally { setBusy(false) }
            }
        }
    )
}

@Composable
private fun ProjectFormDialog(busy: Boolean, onDismiss: () -> Unit, onSave: (JSONObject) -> Unit) {
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("Islamabad") }
    var type by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var monthly by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create property project") },
        text = {
            LazyColumn(Modifier.height(390.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FormField(name, { name = it }, "Project name *") }
                item { FormField(location, { location = it }, "Location") }
                item { FormField(type, { type = it }, "Property type") }
                item { FormField(description, { description = it }, "Description", singleLine = false) }
                item { FormField(target, { target = it }, "Target investment (PKR)") }
                item { FormField(monthly, { monthly = it }, "Monthly payment (PKR)") }
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank() && !busy, onClick = {
                val payload = JSONObject().put("name", name.trim()).put("location", location.trim())
                    .put("property_type", type.trim()).put("description", description.trim()).put("status", "active")
                target.toDoubleOrNull()?.let { payload.put("target_investment", it) }
                monthly.toDoubleOrNull()?.let { payload.put("monthly_payment", it) }
                onSave(payload)
            }) { Text(if (busy) "Saving…" else "Save project") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun FollowupsScreen(
    padding: PaddingValues,
    followups: JSONArray,
    repository: SupabaseRepository,
    loading: Boolean,
    busy: Boolean,
    setBusy: (Boolean) -> Unit,
    onError: (String) -> Unit,
    onRefresh: () -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Follow-up planner", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text("${followups.length()} saved reminders", color = MutedText, fontSize = 12.sp)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, null) }
            Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.Add, null); Text("Add") }
        }
        if (loading) LinearLoading()
        if (followups.length() == 0) EmptyCard("No follow-ups yet", "Add a reminder for a call, meeting or investor update.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items((0 until followups.length()).map { followups.optJSONObject(it) ?: JSONObject() }) { item ->
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(item.optString("title"), fontWeight = FontWeight.SemiBold)
                        Text(item.optString("notes"), color = MutedText, fontSize = 12.sp)
                        Text(item.optString("due_at").ifBlank { "No due date" }, color = BrandBlue, fontSize = 10.sp)
                        Text("Status: ${item.optString("status", "pending")}", color = MutedText, fontSize = 10.sp)
                    }
                }
            }
        }
    }
    if (showAdd) FollowupFormDialog(
        busy = busy,
        onDismiss = { showAdd = false },
        onSave = { item ->
            scope.launch {
                setBusy(true)
                try { repository.addFollowup(item); showAdd = false; onRefresh() }
                catch (e: Exception) { onError(e.message ?: "Could not save reminder.") }
                finally { setBusy(false) }
            }
        }
    )
}

@Composable
private fun FollowupFormDialog(busy: Boolean, onDismiss: () -> Unit, onSave: (JSONObject) -> Unit) {
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New follow-up") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(title, { title = it }, "Reminder title *")
                FormField(notes, { notes = it }, "Notes")
                FormField(due, { due = it }, "Due date/time (ISO, optional)", placeholder = "2026-12-25T15:00:00+05:00")
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank() && !busy, onClick = {
                val item = JSONObject().put("title", title.trim()).put("notes", notes.trim()).put("status", "pending")
                if (due.isNotBlank()) item.put("due_at", due.trim()) else item.put("due_at", JSONObject.NULL)
                onSave(item)
            }) { Text(if (busy) "Saving…" else "Save reminder") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SettingsScreen(padding: PaddingValues, darkMode: Boolean, onThemeChange: () -> Unit, onSignOut: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Appearance", fontWeight = FontWeight.SemiBold)
                    Text(if (darkMode) "Dark mode enabled" else "Light mode enabled", color = MutedText, fontSize = 11.sp)
                }
                IconButton(onClick = onThemeChange) { Icon(if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode, null) }
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(17.dp)) {
                Text("Privacy & security", fontWeight = FontWeight.SemiBold)
                Text("Private account sign-in, Supabase row-level security and server-side AI key handling.", color = MutedText, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(17.dp)) {
                Text("Lead qualification", fontWeight = FontWeight.SemiBold)
                Text("AI scores are evidence-based prioritization suggestions, not proof of wealth, intent or investment capacity.", color = MutedText, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
            Icon(Icons.Default.Logout, null); Spacer(Modifier.size(8.dp)); Text("Sign out")
        }
        Text("Investor Intelligence AI · 1.0.0", color = MutedText, fontSize = 10.sp)
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
    placeholder: String = ""
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = if (placeholder.isBlank()) null else ({ Text(placeholder) }),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    if (value.isNotBlank()) Row {
        Text("$label: ", fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        Text(value, fontSize = 11.sp, color = MutedText)
    }
}

@Composable
private fun SimpleRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = BrandBlue)
            Column(Modifier.padding(start = 11.dp)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, fontSize = 10.sp, color = MutedText)
            }
        }
    }
}

@Composable
private fun EmptyCard(title: String, description: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(18.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(description, color = MutedText, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

@Composable
private fun LinearLoading() {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}
