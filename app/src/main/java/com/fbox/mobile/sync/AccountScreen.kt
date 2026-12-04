package com.fbox.mobile.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.ui.compose.FBoxColors
import com.github.tvbox.osc.ui.compose.FBoxConfirmDialog
import com.github.tvbox.osc.ui.compose.FBoxTheme
import com.github.tvbox.osc.util.ScreenUtils
import java.text.DateFormat
import java.util.Date

internal class AccountScreen : ScreenController() {
    override fun getLayoutResID() = 0

    override fun init() = Unit

    override fun composeContent(): @Composable () -> Unit = { AccountContent() }

    @Composable
    private fun AccountContent() {
        val status by AccountSync.status.collectAsState()
        val session = status.session
        val authenticated = !session?.token.isNullOrEmpty()
        var register by rememberSaveable { mutableStateOf(false) }
        var importGuest by rememberSaveable { mutableStateOf(true) }
        var address by rememberSaveable { mutableStateOf(AccountProfiles.server) }
        var username by rememberSaveable { mutableStateOf(session?.username.orEmpty()) }
        var password by remember { mutableStateOf("") }
        var newPassword by remember { mutableStateOf("") }
        var confirmation by remember { mutableStateOf("") }
        var changing by rememberSaveable { mutableStateOf(false) }
        var signOut by remember { mutableStateOf(false) }
        var mismatch by remember { mutableStateOf(false) }
        val enabled = !status.busy
        val focus = LocalFocusManager.current
        val canAuthenticate = enabled && address.isNotBlank() && username.isNotBlank() && password.isNotEmpty()
        val submitAccount = {
            if (canAuthenticate) {
                focus.clearFocus()
                if (register && password != confirmation) mismatch = true
                else AccountSync.authenticate(address, username, password, register, importGuest && session == null)
            }
        }
        val canChangePassword = enabled && password.isNotEmpty() && newPassword.isNotEmpty()
        val submitPassword = {
            if (canChangePassword) {
                focus.clearFocus()
                if (newPassword != confirmation) mismatch = true
                else AccountSync.changePassword(password, newPassword)
            }
        }

        LaunchedEffect(session?.token) {
            changing = false
            password = ""
            newPassword = ""
            confirmation = ""
        }

        FBoxTheme {
            Box(Modifier.fillMaxSize().background(FBoxColors.Bg), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (ScreenUtils.isTv(this@AccountScreen)) {
                        Text("账号与同步", style = MaterialTheme.typography.titleLarge)
                    }
                    if (session != null) {
                        Text(session.username, style = MaterialTheme.typography.titleLarge)
                    }
                    val feedback = when {
                        status.error != null -> syncErrorText(status.error.orEmpty())
                        status.busy -> "正在处理…"
                        session != null && !authenticated -> "登录已过期，本机数据可以继续使用"
                        status.lastSynced != 0L -> "上次同步 " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                            .format(Date(status.lastSynced))
                        else -> null
                    }
                    if (feedback != null) {
                        Text(feedback, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = if (status.error != null) FBoxColors.Danger else FBoxColors.TextSecondary)
                    }
                    if (!authenticated) {
                        Text(
                            "登录后同步观看记录、续播位置、搜索记录、收藏和配置。",
                            color = FBoxColors.TextSecondary
                        )
                        OutlinedTextField(address, { address = it }, label = { Text("同步服务器地址") },
                            enabled = enabled, modifier = Modifier.fillMaxWidth(), singleLine = true,
                            placeholder = { Text("https://sync.example.com") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next))
                        OutlinedTextField(username, { username = it }, label = { Text("用户名") },
                            enabled = enabled, modifier = Modifier.fillMaxWidth(), singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                        PasswordField(password, "密码", enabled, onDone = if (register) null else submitAccount) {
                            password = it
                            mismatch = false
                        }
                        if (register) {
                            PasswordField(confirmation, "确认密码", enabled, mismatch, submitAccount) {
                                confirmation = it
                                mismatch = false
                            }
                            Text("用户名可用字母、数字、点、下划线和短横线。密码至少 8 个字符。",
                                color = FBoxColors.TextSecondary)
                        }
                        if (session == null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = importGuest, onCheckedChange = { importGuest = it }, enabled = enabled)
                                Text("首次在本机使用此账号时，合并访客记录和配置")
                            }
                        }
                        Button(onClick = submitAccount, enabled = canAuthenticate,
                            modifier = Modifier.fillMaxWidth()) {
                            Text(if (register) "注册并登录" else "登录")
                        }
                        TextButton(onClick = { register = !register; mismatch = false; confirmation = "" }, enabled = enabled) {
                            Text(if (register) "已有账号，去登录" else "注册账号")
                        }
                    } else if (changing) {
                        PasswordField(password, "当前密码", enabled) { password = it }
                        PasswordField(newPassword, "新密码", enabled) { newPassword = it; mismatch = false }
                        PasswordField(confirmation, "确认新密码", enabled, mismatch, submitPassword) {
                            confirmation = it
                            mismatch = false
                        }
                        Text("修改密码后，其他设备需要重新登录。", color = FBoxColors.TextSecondary)
                        Button(onClick = submitPassword, enabled = canChangePassword,
                            modifier = Modifier.fillMaxWidth()) { Text("保存新密码") }
                        TextButton(onClick = {
                            changing = false
                            password = ""
                            newPassword = ""
                            confirmation = ""
                            mismatch = false
                        }, enabled = enabled) { Text("取消") }
                    } else {
                        Button(onClick = AccountSync::syncNow, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                            Text("立即同步")
                        }
                        TextButton(onClick = { changing = true }, enabled = enabled) { Text("修改密码") }
                    }
                    if (session != null && !changing) {
                        TextButton(onClick = { signOut = true }, enabled = enabled) { Text("退出登录") }
                    }
                }
            }
            if (signOut) {
                FBoxConfirmDialog(
                    title = "退出登录",
                    message = "退出后将切换到访客数据。此账号在本机的记录会保留，重新登录后继续同步。",
                    confirmText = "退出",
                    onConfirm = { signOut = false; AccountSync.signOut() },
                    onDismiss = { signOut = false }
                )
            }
        }
    }

    @Composable
    private fun PasswordField(
        value: String,
        label: String,
        enabled: Boolean,
        mismatch: Boolean = false,
        onDone: (() -> Unit)? = null,
        onChange: (String) -> Unit
    ) {
        OutlinedTextField(value, onChange, label = { Text(label) }, enabled = enabled,
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            isError = mismatch,
            supportingText = if (mismatch) ({ Text("两次输入的密码不一致") }) else null,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password,
                imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done),
            keyboardActions = if (onDone == null) KeyboardActions.Default else KeyboardActions(onDone = { onDone() }))
    }
}

private fun syncErrorText(code: String): String = when (code) {
    "invalid_server" -> "请输入有效的 HTTPS 同步服务器地址"
    "invalid_username" -> "用户名需为 3–32 位，首位是字母或数字"
    "invalid_password" -> "密码需至少 8 个字符，且不超过 256 字节"
    "invalid_credentials" -> "用户名或密码错误"
    "incorrect_password" -> "当前密码错误"
    "username_taken" -> "该用户名已被注册"
    "try_later" -> "请求过于频繁，请稍后重试"
    "session_expired" -> "登录已过期，请重新登录以继续同步"
    "unreachable" -> "无法连接同步服务器，请检查网络和服务器地址"
    "entry_too_large" -> "部分记录超出同步大小限制，已保留在本机"
    "account_storage_full" -> "云端空间已满，待同步数据已保留在本机"
    "sync_reset_required" -> "云端数据版本已变化，请联系同步服务器管理员"
    "not_found", "invalid_response" -> "该地址未返回有效的 FBox 同步服务响应"
    else -> "同步服务暂不可用，请稍后重试"
}
