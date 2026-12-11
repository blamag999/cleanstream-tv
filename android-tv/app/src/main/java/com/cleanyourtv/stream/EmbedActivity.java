package com.cleanyourtv.stream;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

/** Plays a provider's public HTTPS embed when its catalog has no direct video URL. */
public final class EmbedActivity extends Activity {
    private FrameLayout content;
    private WebView webView;
    private View fullscreen;
    private boolean loadFailed;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Uri page = getIntent().getData();
        if (page == null || !"https".equals(page.getScheme()) || page.getHost() == null) {
            finish();
            return;
        }
        try {
            webView = new WebView(this);
        } catch (RuntimeException unavailable) {
            Toast.makeText(this, R.string.web_player_unavailable, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        webView.setBackgroundColor(Color.BLACK);
        content = new FrameLayout(this);
        content.setBackgroundColor(Color.BLACK);
        content.setKeepScreenOn(true);
        content.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(content);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri next = request.getUrl();
                return !"https".equals(next.getScheme())
                        || (request.isForMainFrame() && !page.getHost().equalsIgnoreCase(next.getHost()));
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showLoadFailure();
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                if (request.isForMainFrame()) showLoadFailure();
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreen != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                fullscreen = view;
                fullscreenCallback = callback;
                webView.setVisibility(View.INVISIBLE);
                content.addView(view, new FrameLayout.LayoutParams(-1, -1));
            }

            @Override
            public void onHideCustomView() {
                closeFullscreen();
            }
        });
        webView.loadUrl(page.toString());
        webView.requestFocus();
    }

    private void showLoadFailure() {
        if (loadFailed || isFinishing() || isDestroyed()) return;
        loadFailed = true;
        webView.setVisibility(View.INVISIBLE);
        new AlertDialog.Builder(this)
                .setMessage(R.string.web_player_failed)
                .setPositiveButton(R.string.back_to_detail, (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish())
                .show();
    }

    private void closeFullscreen() {
        if (fullscreen == null) return;
        content.removeView(fullscreen);
        fullscreen = null;
        webView.setVisibility(View.VISIBLE);
        WebChromeClient.CustomViewCallback callback = fullscreenCallback;
        fullscreenCallback = null;
        callback.onCustomViewHidden();
    }

    private long backDeadline;

    @Override
    public void onBackPressed() {
        if (fullscreen != null) {
            closeFullscreen();
            backDeadline = 0L;
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (now < backDeadline) {
            finish();
        } else {
            backDeadline = now + 2_000L;
            Toast.makeText(this, R.string.playback_back_again, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            closeFullscreen();
            content.removeView(webView);
            webView.destroy();
        }
        super.onDestroy();
    }
}
