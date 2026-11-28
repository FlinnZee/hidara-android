package com.nimaa.hidara.ui.settings

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nimaa.hidara.R
import com.nimaa.hidara.graph
import com.nimaa.hidara.ui.LocalNav
import com.nimaa.hidara.ui.components.LocalToast
import com.nimaa.hidara.ui.components.PageGutter
import com.nimaa.hidara.ui.pages.BackBar
import com.nimaa.hidara.ui.theme.hidara
import kotlinx.coroutines.launch

/**
 * Google's own sign-in page in a web view. Once it lands on YouTube Music
 * with a session, the cookies are taken (encrypted on this phone) and the
 * page closes; hidara never sees the password.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignInScreen() {
    val context = LocalContext.current
    val graph = context.graph
    val nav = LocalNav.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var finished by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        BackBar()
        Text(
            stringResource(R.string.signin_title), style = MaterialTheme.typography.headlineSmall, color = hidara.fg0,
            modifier = Modifier.padding(horizontal = PageGutter),
        )
        Text(
            stringResource(R.string.signin_note), style = MaterialTheme.typography.bodySmall, color = hidara.fg2,
            modifier = Modifier.padding(horizontal = PageGutter, vertical = 6.dp),
        )
        Spacer(Modifier.height(4.dp))
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = hidara.accent, trackColor = hidara.bg2)
        }
        AndroidView(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            factory = { ctx ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // A plain mobile Chrome: Google turns sign-in away from pages that say they're a web view
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Mobile Safari/537.36"
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            loading = true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            if (finished || url == null || !url.startsWith("https://music.youtube.com")) return
                            val cookies = CookieManager.getInstance().getCookie("https://music.youtube.com") ?: return
                            if (!cookies.contains("SAPISID") && !cookies.contains("__Secure-3PAPISID")) return
                            finished = true
                            graph.account.signIn(cookies)
                            scope.launch {
                                val info = runCatching { graph.ytm.fetchAccountInfo() }.getOrNull()
                                if (info == null) {
                                    graph.ytm.signOut()
                                    finished = false
                                    toast.showSnackbar(context.getString(R.string.signin_failed))
                                    return@launch
                                }
                                graph.ytm.syncSoon()
                                toast.showSnackbar(context.getString(R.string.signin_done, info.name))
                                nav.back()
                            }
                        }
                    }
                    loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F")
                }
            },
        )
    }
}
