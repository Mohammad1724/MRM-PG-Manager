#!/usr/bin/env python3
"""SDK-free probes, NOT an Android/Compose build. Needs JAVA_HOME and KOTLIN_HOME (1.9.24).
Compiles actual pure helpers, selected test sources and exact extracted UsersUiState methods.
Android, API/cache/storage, lifecycle, settings model and feedback are explicit small doubles.
All generated files stay in .cache/ux-regressions. No network or real panel is used.
"""
from pathlib import Path
import os, re, subprocess
ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / '.cache/ux-regressions'
OUT.mkdir(parents=True, exist_ok=True)
SRC = ROOT / 'app/src/main/java/com/mrm/pgmanager'
TEST = ROOT / 'app/src/test/java/com/mrm/pgmanager'
KOTLIN = Path(os.environ['KOTLIN_HOME'])
JAVA = Path(os.environ['JAVA_HOME']) / 'bin/java'

def write(name, text):
    path = OUT / name
    path.write_text(text)
    return str(path)

def block(text, marker):
    start = text.index(marker)
    begin = text.index('{', start)
    depth = 1
    i = begin + 1
    while depth:
        depth += (text[i] == '{') - (text[i] == '}')
        i += 1
    return text[start:i]

models = (SRC / 'data/model/Models.kt').read_text()
state = (SRC / 'ui/screens/UsersUiState.kt').read_text()
files = []
files += [write('Models.kt', '''package com.mrm.pgmanager.data.model
''' + '\n'.join(block(models, marker) for marker in ['data class PanelUser(', 'enum class UserFilter(', 'data class UserQuery(', 'enum class UserSort(']) + '''
data class Session(val baseUrl: String, val token: String, val username: String)
class NextPlan
class MonitoringSettings(val offlineCacheEnabled: Boolean = false, val nearExpiryDays: Int = 7,
 val notificationsEnabled: Boolean = false, val notifyUserActions: Boolean = false)
data class UsersPage(val users: List<PanelUser>, val total: Int)
data class SystemStats(val onlineUsers: Int = 0)
''')]
files += [write('Android.kt', '''package android.content
open class Context { fun getString(id: Int, vararg args: Any?): String = "message:$id" }
''')]
keys = sorted(set(re.findall(r'R\.string\.(\w+)', state)))
files += [write('R.kt', 'package com.mrm.pgmanager\nobject R { object string {\n' + '\n'.join(f'const val {key} = {i+1}' for i, key in enumerate(keys)) + '\n} }')]
files += [write('Cache.kt', '''package com.mrm.pgmanager.data.cache
object PanelCache { fun put(key: String, value: Any?) {} ; fun invalidate(key: String) {} }
''')]
files += [write('Access.kt', '''package com.mrm.pgmanager.data
object AdminAccess { fun can(a: String, b: String) = true }
''')]
files += [write('Api.kt', '''package com.mrm.pgmanager.data.api
import com.mrm.pgmanager.data.model.*
object PanelApi {
 var page: suspend (UserQuery) -> UsersPage = { UsersPage(emptyList(), 0) }
 suspend fun usersPage(session: Session, query: UserQuery) = page(query)
 suspend fun systemStats(session: Session) = SystemStats()
 fun isUnauthorized(error: Throwable?) = false
}
''')]
files += [write('Store.kt', '''package com.mrm.pgmanager.data.storage
import com.mrm.pgmanager.data.model.*
class SessionStore(var session: Session) {
 fun read() = session
 fun usersCacheAgeMs(s: Session): Long? = 0L
 fun saveUsersCache(s: Session, users: List<PanelUser>) {}
 fun invalidateUsersCache(s: Session) {}
 fun readUsersCache(s: Session): Pair<List<PanelUser>, Long>? = null
 fun readMonitoringSettings() = MonitoringSettings()
}
''')]
files += [write('Utils.kt', '''package com.mrm.pgmanager.utils
import android.content.Context
import kotlinx.coroutines.CompletableDeferred
enum class ApiErrorKind { FORBIDDEN, UNAUTHORIZED, WRITE_UNCONFIRMED, OTHER }
object ApiErrorMapper {
 fun kindOf(e: Throwable?) = ApiErrorKind.OTHER
 fun isTransient(k: ApiErrorKind) = false
 fun friendly(c: Context, e: Throwable?) = e?.message ?: "failure"
 fun technical(e: Throwable?) = e?.message ?: "failure"
}
object NetworkStatus {
 var online = true
 var signal = CompletableDeferred<Boolean>()
 fun isOnline(c: Context) = online
 suspend fun awaitOnline(c: Context) = signal.await()
}
object Haptics { fun confirm(c: Context) {} }
object CardText { fun toPersianDigits(s: String) = s }
object NotificationIds { fun userAction(a: String, b: String) = 1 }
object NotificationHelper {
 const val CHANNEL_ACTIONS = "actions"
 fun post(c: Context, id: Int, channel: String, title: String, message: String) {}
}
''')]
files += [write('Feedback.kt', '''package com.mrm.pgmanager.ui.feedback
object AppFeedback {
 fun error(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null, detail: String? = null) {}
 fun success(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {}
 fun info(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {}
}
''')]
files += [write('Lifecycle.kt', '''package androidx.lifecycle
open class ViewModel { protected open fun onCleared() {} }
''')]
files += [write('Assertions.kt', '''package org.junit
@Target(AnnotationTarget.FUNCTION) @Retention(AnnotationRetention.RUNTIME) annotation class Test
object Assert {
 fun assertTrue(value: Boolean) { check(value) { "Expected true" } }
 fun assertFalse(value: Boolean) { check(!value) { "Expected false" } }
 fun assertEquals(expected: Any?, actual: Any?) { check(expected == actual) { "$expected != $actual" } }
 fun assertSame(expected: Any?, actual: Any?) { check(expected === actual) { "Expected same instance" } }
 fun assertNotSame(expected: Any?, actual: Any?) { check(expected !== actual) { "Expected distinct instances" } }
}
''')]
# Settings tests below test the actual merge helper, not JSON parsing/serialization.
files += [write('SettingsModels.kt', '''package com.mrm.pgmanager.data.model
data class PanelCustomVariable(val key: String, val value: String = "")
data class PanelGeneralSection(val defaultMethod: String = "default", val onHoldTimeoutAction: String = "activate", val customVariables: List<PanelCustomVariable> = emptyList())
class PanelSubscriptionSection
class PanelHwidSection
class PanelNotificationSection
class PanelRuntimeSettings
class PanelCleanupSettings
class PanelNotificationEnableSection
class PanelTelegramBotSection
class PanelWebhookSection
class PanelSettings(val general: PanelGeneralSection, val subscription: PanelSubscriptionSection,
 val hwid: PanelHwidSection, val notifications: PanelNotificationSection,
 val runtime: PanelRuntimeSettings? = null, val cleanup: PanelCleanupSettings? = null,
 val notificationEnable: PanelNotificationEnableSection = PanelNotificationEnableSection(),
 val telegramBot: PanelTelegramBotSection? = null, val webhook: PanelWebhookSection? = null)
''')]
probe = '''package com.mrm.pgmanager.ui.screens
import android.content.Context
import com.mrm.pgmanager.R
import com.mrm.pgmanager.data.api.PanelApi
import com.mrm.pgmanager.data.cache.PanelCache
import com.mrm.pgmanager.data.model.*
import com.mrm.pgmanager.data.storage.SessionStore
import com.mrm.pgmanager.utils.*
import kotlinx.coroutines.*
internal const val PAGE_SIZE = 60
internal class UsersUiState(val scope: CoroutineScope) {
 val context = Context()
 val session = Session("panel", "token", "admin")
 val store = SessionStore(session)
 val requests = UsersRequestGate()
 var listJob: Job? = null; var moreJob: Job? = null
 var queryClock = java.time.Instant.now()
 var activeQuery: UserQuery? = null
 var users = emptyList<PanelUser>(); val usersKey = "users"
 var selectedUserIds = emptySet<Long>()
 var query = ""; var currentFilter = UserFilter.ALL; var groupFilterId: Int? = null
 var ownerFilter: String? = null; var currentSort = UserSort.CREATED
 var monitoringSettings = MonitoringSettings()
 var loading = false; var loadingMore = false; var endReached = false
 var pageError: String? = null; var error: String? = null
 var offlineAt: Long? = null; var totalMatches = 0; var onlineCount = 0
 var counts: SystemStats? = null
 class Cell(var value: Float); val scrollOffset = Cell(0f)
 val serverMode get() = currentFilter.serverSide
 var editorSaving = false; var editorError: String? = null; var editorWriteUnconfirmed = false
 var editorCommitVersion = 0L
 var actionsInFlight = 0
 val actionBusy: Boolean get() = actionsInFlight > 0
 val hwidCountMemory = mutableMapOf<Long, Int>()
 var createUser = true; var selectedUser: PanelUser? = null
 var onEditorCommitted: (Long?) -> Unit = {}
 var onSessionExpired: () -> Unit = {}
 var waitingAction = false; var waitingLabel = ""
 val pendingOfflineAction = PendingUserAction()
 var reloads = 0
 fun load(resetHeader: Boolean = true, silent: Boolean = false) { reloads++ }
'''
methods = ['changeScope', 'cancelWaitingAction', 'saveEditor', 'buildQuery', 'loadPage', 'loadMore', 'runAction']
probe += state[state.index('    fun isDefaultView('):state.index('    fun buildQuery(')]
probe += block(state, '    private fun preserveHwidCounts(')
probe += '\n'.join(block(state, '    fun ' + name + '(') for name in methods)
probe += '\ncompanion object {\n' + block(state, '        fun processUsers(') + '\n}\n}\n'
files += [write('UsersProbe.kt', probe)]
normalize = block((SRC / 'utils/FormatBytes.kt').read_text(), 'fun normalizePersianDigits(')
files += [write('Normalize.kt', 'package com.mrm.pgmanager.utils\n' + normalize)]
for path in ['ui/screens/UsersRequestGate.kt','ui/screens/SessionMemory.kt','ui/screens/SettingsSectionUpdate.kt',
 'ui/dialogs/BulkUserCreator.kt','utils/PendingUserAction.kt','utils/FormDuration.kt','utils/NotificationTarget.kt',
 'utils/DateLogic.kt','utils/JalaliCalendar.kt','data/model/DebtorInfo.kt']:
    files.append(str(SRC / path))
test_classes = ['ui/screens/UsersUxRegressionTest', 'ui/screens/SessionMemoryTest',
 'ui/screens/SettingsSectionUpdateTest', 'utils/UxInputAndNotificationTest',
 'utils/PendingUserActionTest', 'ui/dialogs/BulkUserCreatorTest']
files += [str(TEST / (path + '.kt')) for path in test_classes]
files += [str(ROOT / 'tools/tests/UsersLoaderProbeTest.kt')]
test_classes += ['ui/screens/UsersLoaderProbeTest']
runner = '''fun main() {
 var total = 0
'''
for name in test_classes:
    runner += f''' run {{ val cls = Class.forName("com.mrm.pgmanager.{name.replace('/', '.')}")
 val instance = cls.getDeclaredConstructor().newInstance()
 for (method in cls.declaredMethods.filter {{ it.isAnnotationPresent(org.junit.Test::class.java) }}) {{
  try {{ method.invoke(instance); println("PASS ${{cls.simpleName}}: ${{method.name}}"); total++ }}
  catch (e: java.lang.reflect.InvocationTargetException) {{ throw e.targetException }}
 }} }}
'''
runner += ''' println("$total SDK-free assertions/scenarios passed; Android integration not tested.")
}
'''
files += [write('Runner.kt', runner)]
classpath = str(KOTLIN / 'lib/kotlinx-coroutines-core-jvm.jar')
jar = str(OUT / 'tests.jar')
subprocess.run([str(KOTLIN / 'bin/kotlinc'), '-nowarn', *files, '-cp', classpath, '-include-runtime', '-d', jar], check=True, cwd=ROOT)
subprocess.run([str(JAVA), '-cp', jar + os.pathsep + classpath, 'RunnerKt'], check=True, cwd=ROOT)
