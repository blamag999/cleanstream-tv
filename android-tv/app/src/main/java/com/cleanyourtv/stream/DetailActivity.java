package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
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
    private TextView statusView;
    private View playButton;
    private View chooseButton;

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
        statusView = findViewById(R.id.detailStatus);
        playButton = findViewById(R.id.btnPlay);
        chooseButton = findViewById(R.id.btnChooseStream);

        titleView.setText(item.title);
        summaryView.setText(item.summary != null && !item.summary.isEmpty()
                ? item.summary : getString(R.string.no_summary));
        if ("m3u".equals(source.type)) posterView.setScaleType(ImageView.ScaleType.FIT_CENTER);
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
        if (links == null || links.isEmpty()) {
            statusView.setText(R.string.no_links);
            return;
        }
        statusView.setVisibility(View.GONE);
        playButton.setVisibility(View.VISIBLE);
        playButton.setOnClickListener(v -> play(links.get(0)));
        if (links.size() > 1) {
            chooseButton.setVisibility(View.VISIBLE);
            chooseButton.setOnClickListener(v -> {
                CharSequence[] labels = new CharSequence[links.size()];
                for (int i = 0; i < links.size(); i++) labels[i] = links.get(i).label;
                new AlertDialog.Builder(this)
                        .setTitle(R.string.choose_stream)
                        .setItems(labels, (dialog, which) -> play(links.get(which)))
                        .show();
            });
        }
        playButton.requestFocus();
    }

    private void play(SourceConfig.StreamLink link) {
        PlayerActivity.launch(this, source, link.label, link.url);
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
