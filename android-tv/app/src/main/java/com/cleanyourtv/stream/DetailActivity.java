package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Simple, clean detail page: Poster, Title, Summary, Watch Links, and Per-Source Skip Ranges. */
public final class DetailActivity extends Activity {

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private static SourceConfig.Source pendingSource;
    private static SourceConfig.MediaItem pendingItem;

    private SourceConfig.Source source;
    private SourceConfig.MediaItem item;
    private ImageView posterView;
    private TextView titleView;
    private TextView summaryView;
    private LinearLayout linksContainer;

    public static void launch(Context ctx, SourceConfig.Source source, SourceConfig.MediaItem item) {
        pendingSource = source;
        pendingItem = item;
        ctx.startActivity(new Intent(ctx, DetailActivity.class));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        source = pendingSource;
        item = pendingItem;
        if (source == null || item == null) {
            finish();
            return;
        }

        posterView = findViewById(R.id.detailPoster);
        titleView = findViewById(R.id.detailTitle);
        summaryView = findViewById(R.id.detailSummary);
        linksContainer = findViewById(R.id.linksContainer);

        titleView.setText(item.title);
        summaryView.setText(item.summary != null && !item.summary.isEmpty()
                ? item.summary : getString(R.string.no_summary));
        ImageLoader.load(posterView, item.poster);

        findViewById(R.id.btnSkipRanges).setOnClickListener(v -> showSkipRangesEditor());
        loadDetail();
    }

    private void loadDetail() {
        IO.execute(() -> {
            SourceConfig.DetailResult detail;
            try {
                detail = SourceConfig.fetchDetail(source, item);
            } catch (Exception e) {
                detail = new SourceConfig.DetailResult(item.title, item.poster, item.summary, java.util.Collections.emptyList());
            }
            final SourceConfig.DetailResult result = detail;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                titleView.setText(result.title);
                if (result.summary != null && !result.summary.isEmpty()) {
                    summaryView.setText(result.summary);
                }
                if (result.poster != null && !result.poster.isEmpty()) {
                    ImageLoader.load(posterView, result.poster);
                }
                renderLinks(result.links);
            });
        });
    }

    private void renderLinks(List<SourceConfig.StreamLink> links) {
        linksContainer.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        if (links == null || links.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.no_links);
            empty.setTextColor(0x99FFFFFF);
            empty.setTextSize(15f);
            linksContainer.addView(empty);
            return;
        }
        for (int i = 0; i < links.size(); i++) {
            SourceConfig.StreamLink link = links.get(i);
            TextView btn = new TextView(this, null, 0, R.style.PillButton);
            btn.setText(link.label);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(46 * density));
            lp.bottomMargin = Math.round(8 * density);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> PlayerActivity.launch(this, source, link.label, link.url));
            linksContainer.addView(btn);
            if (i == 0) btn.requestFocus();
        }
    }

    private void showSkipRangesEditor() {
        List<SkipRanges.Range> current = SourceConfig.effectiveSkipRanges(this, source);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(SkipRanges.formatText(current));
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.skip_ranges_title, source.name))
                .setMessage(R.string.skip_ranges_hint)
                .setView(input)
                .setPositiveButton(R.string.save, (d, w) -> {
                    SourceConfig.saveSkipRangesOverride(this, source.id, input.getText().toString());
                    Toast.makeText(this, R.string.save, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
