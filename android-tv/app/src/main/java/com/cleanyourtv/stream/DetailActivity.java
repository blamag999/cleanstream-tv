package com.cleanyourtv.stream;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Simple, clean detail page: Poster, Title, Summary, and Watch Links. */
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
    private boolean resumeOnOpen;

    public static void launch(Context ctx, SourceConfig.Source source, SourceConfig.MediaItem item) {
        launch(ctx, source, item, false);
    }

    static void launch(Context ctx, SourceConfig.Source source, SourceConfig.MediaItem item, boolean resume) {
        pendingSource = source;
        pendingItem = item;
        ctx.startActivity(new Intent(ctx, DetailActivity.class).putExtra("resume", resume));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        source = pendingSource;
        item = pendingItem;
        resumeOnOpen = savedInstanceState == null && getIntent().getBooleanExtra("resume", false);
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
                item = new SourceConfig.MediaItem(item.sourceId, item.id, result.title,
                        result.poster == null || result.poster.isEmpty() ? item.poster : result.poster,
                        result.summary, item.directStreamUrl);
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
        WatchHistory.Entry history = WatchHistory.find(this, item);
        SourceConfig.StreamLink defaultLink = links.get(0);
        SourceConfig.StreamLink recorded = null;
        if (history != null) {
            for (SourceConfig.StreamLink link : links) {
                if (!link.embedded && history.episode.equals(link.label)) {
                    recorded = link;
                    break;
                }
            }
        }
        SourceConfig.StreamLink playLink = recorded == null ? defaultLink : recorded;
        if (recorded != null) ((TextView) playButton).setText(R.string.resume_play);
        if (resumeOnOpen && recorded != null) play(recorded);
        resumeOnOpen = false;
        playButton.setOnClickListener(v -> play(playLink));
        if (links.size() > 1) {
            chooseButton.setVisibility(View.VISIBLE);
            chooseButton.setOnClickListener(v -> {
                CharSequence[] labels = new CharSequence[links.size()];
                for (int i = 0; i < links.size(); i++) labels[i] = links.get(i).label;
                TvMenu.show(this, R.string.choose_stream, labels, -1, which -> play(links.get(which)));
            });
        }
        playButton.requestFocus();
    }

    private void play(SourceConfig.StreamLink link) {
        if (link.embedded) {
            startActivity(new Intent(this, EmbedActivity.class).setData(android.net.Uri.parse(link.url)));
        } else {
            PlayerActivity.launch(this, source, item, link);
        }
    }
}
