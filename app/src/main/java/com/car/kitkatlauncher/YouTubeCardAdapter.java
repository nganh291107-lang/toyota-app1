package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SoundCloud-inspired dark track-feed adapter for all YouTube home, search, history,
 * favorites, playlist, channel, and offline car media sections (minSdk 16 compatible).
 */
public final class YouTubeCardAdapter extends BaseAdapter {

    public static final String CHANNEL_CARD_PREFIX = "CHANNEL_CARD|";

    public static final int COLOR_ROW_IDLE = 0xFF121316;
    public static final int COLOR_ROW_IDLE_STROKE = 0x12FFFFFF;
    public static final int COLOR_ROW_ACTIVE = 0xFF181A1F;
    public static final int COLOR_ROW_ACTIVE_STROKE = 0x55FF5500;
    public static final int COLOR_PILL_BG = 0xFF23252A;
    public static final int COLOR_PILL_PRESSED = 0xFF32353D;
    public static final int COLOR_PILL_STROKE = 0xFF32353B;
    public static final int COLOR_PILL_FAV_BG = 0x2BFF5500;
    public static final int COLOR_PILL_FAV_STROKE = 0x73FF5500;
    public static final int COLOR_SC_ORANGE = 0xFFFF5500;
    public static final int COLOR_PLAY_IDLE_BG = 0xFFFFFFFF;
    public static final int COLOR_PLAY_IDLE_PRESSED = 0xFFE5E7EB;
    public static final int COLOR_PLAY_INK = 0xFF111111;
    public static final int COLOR_TEXT_PRIMARY = 0xFFF5F6F8;
    public static final int COLOR_TEXT_MUTED = 0xFF8E929B;
    public static final int COLOR_TEXT_DATE = 0xFF7D828C;
    public static final int COLOR_FALLBACK_BG = 0xFF1D2026;
    public static final int COLOR_FALLBACK_STROKE = 0x24FFFFFF;

    public interface Listener {
        void onCardClicked(YouTubeResolver.SearchItem item, int position);
        void onFavoriteToggled(YouTubeResolver.SearchItem item);
        void onDownloadClicked(YouTubeResolver.SearchItem item);
        void onOpenChannel(YouTubeResolver.SearchItem item);
        void onMoreActions(YouTubeResolver.SearchItem item, int position);
        boolean isFavorite(String videoId);
        String getActiveVideoId();
        void bindThumbnail(String videoId, ImageView targetImg);
    }

    /** Optional SoundCloud action hooks (wired by MainActivity without breaking existing Listener). */
    public interface ExtraActionsListener {
        void onPlayNext(YouTubeResolver.SearchItem item, int position);
        void onAddToPlaylist(YouTubeResolver.SearchItem item, int position);
        int getActiveProgressPermille(String videoId);
        void onSeekPermille(String videoId, int permille);
    }

    static final class CardDisplayMeta {
        final String channelLabel;
        final String dateLabel;
        final String durationBadge;
        final String statsLabel;
        final boolean showPlayStatIcon;

        CardDisplayMeta(
                String channelLabel,
                String dateLabel,
                String durationBadge,
                String statsLabel,
                boolean showPlayStatIcon) {
            this.channelLabel = channelLabel;
            this.dateLabel = dateLabel;
            this.durationBadge = durationBadge;
            this.statsLabel = statsLabel;
            this.showPlayStatIcon = showPlayStatIcon;
        }
    }

    private static final class ViewHolder {
        View rowContainer;
        RoundedClipFrameLayout coverClipBox;
        ImageView imgThumb;
        View layoutFallback;
        ImageView imgFallbackIcon;
        TextView txtFallbackLabel;
        ImageView btnPlay;
        View dotActive;
        ImageView imgAvatar;
        TextView txtSub;
        TextView txtDate;
        TextView txtTitle;
        View frameWave;
        OvertoneWaveformView waveView;
        TextView txtDuration;
        View rowActions;
        ImageView btnFav;
        ImageView btnDownload;
        ImageView btnPlayNext;
        ImageView btnQueue;
        ImageView btnMore;
        ImageView imgStatIcon;
        TextView txtStats;
        View dividerRow;

        Drawable rowBgIdle;
        Drawable rowBgActive;
        Drawable playBgIdle;
        Drawable playBgActive;
        Drawable favBgIdle;
        Drawable favBgActive;
    }

    private final Context context;
    private final List<YouTubeResolver.SearchItem> items;
    private final Listener listener;
    private ExtraActionsListener extraListener;
    private CockpitThemeEngine.ThemeSpec themeSpec = CockpitThemeEngine.getSpec(CockpitThemeEngine.DEFAULT_THEME);

    private final int coverNormalPx;
    private final int coverCompactPx;

    private final Drawable downloadIcon;
    private final Drawable heartOutlineIcon;
    private final Drawable heartFilledIcon;
    private final Drawable playNextIcon;
    private final Drawable queueAddIcon;
    private final Drawable moreIcon;
    private final Drawable playStatIcon;
    private final Drawable playCircleIdleIcon;
    private final Drawable pauseCircleActiveIcon;
    private final Drawable localAudioBadge;
    private final Drawable localVideoBadge;
    private final Drawable searchBadge;
    private final Map<String, Drawable> avatarCache = new HashMap<>();

    public YouTubeCardAdapter(Context context, List<YouTubeResolver.SearchItem> items, Listener listener) {
        this.context = context;
        this.items = items;
        this.listener = listener;
        this.coverNormalPx = CarPlayIcons.dp(context, 106);
        this.coverCompactPx = CarPlayIcons.dp(context, 52);

        this.downloadIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_DOWNLOAD, 15, COLOR_TEXT_PRIMARY);
        this.heartOutlineIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_YT_HEART_OUTLINE, 15, COLOR_TEXT_PRIMARY);
        this.heartFilledIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_YT_HEART_FILLED, 15, COLOR_SC_ORANGE);
        this.playNextIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_PLAY_NEXT, 15, COLOR_TEXT_PRIMARY);
        this.queueAddIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_QUEUE_ADD, 15, COLOR_TEXT_PRIMARY);
        this.moreIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_MORE, 15, COLOR_TEXT_MUTED);
        this.playStatIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_PLAY_STAT, 11, COLOR_TEXT_MUTED);
        this.playCircleIdleIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_PLAY, 17, COLOR_PLAY_INK);
        this.pauseCircleActiveIcon = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_PAUSE, 17, 0xFFFFFFFF);
        this.localAudioBadge = CarPlayIcons.createSquircleIcon(context, CarPlayIcons.ICON_LOCAL_MEDIA, 36);
        this.localVideoBadge = CarPlayIcons.createYouTubeLogoBadge(context, 40, 28);
        this.searchBadge = CarPlayIcons.createGlyph(context, CarPlayIcons.GLYPH_SEARCH, 26, COLOR_SC_ORANGE);
    }

    public void setExtraActionsListener(ExtraActionsListener extraListener) {
        this.extraListener = extraListener;
        notifyDataSetChanged();
    }

    public void setThemeSpec(CockpitThemeEngine.ThemeSpec spec) {
        if (spec == null) return;
        this.themeSpec = spec;
        notifyDataSetChanged();
    }

    public CockpitThemeEngine.ThemeSpec getThemeSpec() {
        return themeSpec;
    }

    @Override
    public int getCount() {
        return items != null ? items.size() : 0;
    }

    @Override
    public YouTubeResolver.SearchItem getItem(int position) {
        if (items == null || position < 0 || position >= items.size()) return null;
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(final int position, View convertView, ViewGroup parent) {
        View card = convertView;
        ViewHolder h;
        if (card == null) {
            card = LayoutInflater.from(context).inflate(R.layout.item_youtube_card, parent, false);
            h = initViewHolder(card);
            card.setTag(h);
        } else {
            h = (ViewHolder) card.getTag();
            if (h == null) {
                h = initViewHolder(card);
                card.setTag(h);
            }
        }

        final YouTubeResolver.SearchItem item = getItem(position);
        if (item == null) return card;

        String pub = item.publishedText != null ? item.publishedText : "";
        boolean isChannelCard = pub.startsWith(CHANNEL_CARD_PREFIX);
        boolean isFollowedChannel = pub.contains("|followed");
        boolean isOfflineVideo = pub.startsWith("VIDEO");
        boolean isOfflineAudio = pub.startsWith("NHẠC");
        final String vid = YouTubeResolver.extractVideoId(item.videoId);
        boolean isKeywordRow = !isChannelCard && !isOfflineVideo && !isOfflineAudio && (vid == null || vid.isEmpty());
        boolean compactRow = isChannelCard || isKeywordRow;

        String activeVid = listener != null ? YouTubeResolver.extractVideoId(listener.getActiveVideoId()) : null;
        boolean isNowPlaying = !isChannelCard && vid != null && vid.equals(activeVid);

        updateCoverBoxLayout(h, compactRow, isChannelCard);
        bindArtwork(h, item, vid, isChannelCard, isOfflineVideo, isOfflineAudio);

        if (h.rowContainer != null) {
            h.rowContainer.setBackgroundDrawable(isNowPlaying ? h.rowBgActive : h.rowBgIdle);
            if (h.rowContainer instanceof LinearLayout) {
                ((LinearLayout) h.rowContainer).setGravity(compactRow ? Gravity.CENTER_VERTICAL : Gravity.TOP);
            }
        }
        if (h.dividerRow != null) {
            h.dividerRow.setVisibility(View.GONE);
        }

        CardDisplayMeta meta = resolveCardMeta(item, isNowPlaying);

        if (h.dotActive != null) {
            h.dotActive.setVisibility(isNowPlaying ? View.VISIBLE : View.GONE);
        }
        if (h.btnPlay != null) {
            if (compactRow) {
                h.btnPlay.setVisibility(View.GONE);
                h.btnPlay.setOnClickListener(null);
            } else {
                h.btnPlay.setVisibility(View.VISIBLE);
                h.btnPlay.setBackgroundDrawable(isNowPlaying ? h.playBgActive : h.playBgIdle);
                h.btnPlay.setImageDrawable(isNowPlaying ? pauseCircleActiveIcon : playCircleIdleIcon);
                h.btnPlay.setOnClickListener(v -> {
                    if (listener != null) listener.onCardClicked(item, position);
                });
            }
        }

        bindWaveform(h, item, vid, compactRow, isNowPlaying, meta.durationBadge);
        bindActionRow(h, item, position, vid, isChannelCard, isOfflineVideo, isOfflineAudio, isKeywordRow, meta);

        if (h.imgAvatar != null) {
            if (isChannelCard || isKeywordRow) {
                h.imgAvatar.setVisibility(View.GONE);
            } else {
                h.imgAvatar.setVisibility(View.VISIBLE);
                h.imgAvatar.setImageDrawable(getCachedAvatar(meta.channelLabel));
            }
        }

        if (h.txtTitle != null) {
            h.txtTitle.setText(item.title != null ? item.title : "");
            h.txtTitle.setTextColor(isNowPlaying ? COLOR_SC_ORANGE : COLOR_TEXT_PRIMARY);
        }
        if (h.txtSub != null) {
            h.txtSub.setText(meta.channelLabel);
            h.txtSub.setTextColor(COLOR_TEXT_MUTED);
        }
        if (h.txtDate != null) {
            if (meta.dateLabel.isEmpty()) {
                h.txtDate.setVisibility(View.GONE);
                h.txtDate.setText("");
            } else {
                h.txtDate.setVisibility(View.VISIBLE);
                h.txtDate.setText(meta.dateLabel);
                h.txtDate.setTextColor(isNowPlaying ? COLOR_SC_ORANGE : COLOR_TEXT_DATE);
            }
        }
        if (h.txtFallbackLabel != null) {
            h.txtFallbackLabel.setTextColor(COLOR_TEXT_PRIMARY);
        }

        boolean canOpenChannel = !isOfflineVideo && !isOfflineAudio && !isKeywordRow
                && !YouTubeLibraryStore.sanitizeChannelName(item.author).isEmpty();
        if (canOpenChannel) {
            View.OnClickListener chClick = v -> {
                if (listener != null) listener.onOpenChannel(item);
            };
            if (h.imgAvatar != null) h.imgAvatar.setOnClickListener(chClick);
            if (h.txtSub != null) h.txtSub.setOnClickListener(chClick);
        } else {
            if (h.imgAvatar != null) h.imgAvatar.setOnClickListener(null);
            if (h.txtSub != null) h.txtSub.setOnClickListener(null);
        }

        card.setOnClickListener(v -> {
            if (listener != null) listener.onCardClicked(item, position);
        });
        return card;
    }

    private ViewHolder initViewHolder(View card) {
        ViewHolder h = new ViewHolder();
        h.rowContainer = card.findViewById(R.id.rowYtContainer);
        h.coverClipBox = card.findViewById(R.id.coverClipBox);
        h.imgThumb = card.findViewById(R.id.imgYtCardThumb);
        h.layoutFallback = card.findViewById(R.id.layoutYtCardFallback);
        h.imgFallbackIcon = card.findViewById(R.id.imgYtCardFallbackIcon);
        h.txtFallbackLabel = card.findViewById(R.id.txtYtCardFallbackLabel);
        h.btnPlay = card.findViewById(R.id.btnYtCardPlay);
        h.dotActive = card.findViewById(R.id.dotYtCardActive);
        h.imgAvatar = card.findViewById(R.id.imgYtCardAvatar);
        h.txtSub = card.findViewById(R.id.txtYtCardSub);
        h.txtDate = card.findViewById(R.id.txtYtCardDate);
        h.txtTitle = card.findViewById(R.id.txtYtCardTitle);
        h.frameWave = card.findViewById(R.id.frameYtWave);
        h.waveView = card.findViewById(R.id.waveYtCard);
        h.txtDuration = card.findViewById(R.id.txtYtCardDuration);
        h.rowActions = card.findViewById(R.id.rowYtActions);
        h.btnFav = card.findViewById(R.id.btnYtCardFav);
        h.btnDownload = card.findViewById(R.id.btnYtCardDownload);
        h.btnPlayNext = card.findViewById(R.id.btnYtCardPlayNext);
        h.btnQueue = card.findViewById(R.id.btnYtCardQueue);
        h.btnMore = card.findViewById(R.id.btnYtCardMore);
        h.imgStatIcon = card.findViewById(R.id.imgYtCardStatIcon);
        h.txtStats = card.findViewById(R.id.txtYtCardStats);
        h.dividerRow = card.findViewById(R.id.dividerYtRow);

        h.rowBgIdle = CockpitThemeEngine.makeRoundedRect(context, COLOR_ROW_IDLE, COLOR_ROW_IDLE_STROKE, 8);
        h.rowBgActive = CockpitThemeEngine.makeRoundedRect(context, COLOR_ROW_ACTIVE, COLOR_ROW_ACTIVE_STROKE, 8);
        h.playBgIdle = CockpitThemeEngine.makeOval(context, COLOR_PLAY_IDLE_BG, COLOR_PLAY_IDLE_PRESSED, 0);
        h.playBgActive = CockpitThemeEngine.makeOval(context, COLOR_SC_ORANGE, 0xFFE04800, 0);
        h.favBgIdle = CockpitThemeEngine.makeInteractiveRect(context, COLOR_PILL_BG, COLOR_PILL_PRESSED, COLOR_PILL_STROKE, 4);
        h.favBgActive = CockpitThemeEngine.makeInteractiveRect(context, COLOR_PILL_FAV_BG, COLOR_PILL_PRESSED, COLOR_PILL_FAV_STROKE, 4);

        if (h.coverClipBox != null) {
            h.coverClipBox.setCornerRadiusDp(6f);
            h.coverClipBox.setBackgroundDrawable(
                    CockpitThemeEngine.makeRoundedRect(context, COLOR_FALLBACK_BG, COLOR_FALLBACK_STROKE, 6));
        }
        if (h.layoutFallback != null) {
            h.layoutFallback.setBackgroundDrawable(
                    CockpitThemeEngine.makeRoundedRect(context, COLOR_FALLBACK_BG, COLOR_FALLBACK_STROKE, 6));
        }
        if (h.dotActive != null) {
            h.dotActive.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(context, COLOR_SC_ORANGE, 0, 3));
        }
        if (h.waveView != null) {
            h.waveView.setWaveformStyle(OvertoneWaveformView.STYLE_SOUNDCLOUD);
        }
        if (h.btnDownload != null) {
            h.btnDownload.setBackgroundDrawable(
                    CockpitThemeEngine.makeInteractiveRect(context, COLOR_PILL_BG, COLOR_PILL_PRESSED, COLOR_PILL_STROKE, 4));
            h.btnDownload.setImageDrawable(downloadIcon);
        }
        if (h.btnPlayNext != null) {
            h.btnPlayNext.setBackgroundDrawable(
                    CockpitThemeEngine.makeInteractiveRect(context, COLOR_PILL_BG, COLOR_PILL_PRESSED, COLOR_PILL_STROKE, 4));
            h.btnPlayNext.setImageDrawable(playNextIcon);
        }
        if (h.btnQueue != null) {
            h.btnQueue.setBackgroundDrawable(
                    CockpitThemeEngine.makeInteractiveRect(context, COLOR_PILL_BG, COLOR_PILL_PRESSED, COLOR_PILL_STROKE, 4));
            h.btnQueue.setImageDrawable(queueAddIcon);
        }
        if (h.btnMore != null) {
            h.btnMore.setBackgroundDrawable(
                    CockpitThemeEngine.makeInteractiveRect(context, COLOR_PILL_BG, COLOR_PILL_PRESSED, COLOR_PILL_STROKE, 4));
            h.btnMore.setImageDrawable(moreIcon);
        }
        if (h.imgStatIcon != null) {
            h.imgStatIcon.setImageDrawable(playStatIcon);
        }
        return h;
    }

    private void updateCoverBoxLayout(ViewHolder h, boolean compactRow, boolean isChannelCard) {
        if (h.coverClipBox == null) return;
        int targetSize = compactRow ? coverCompactPx : coverNormalPx;
        ViewGroup.LayoutParams lp = h.coverClipBox.getLayoutParams();
        if (lp != null && (lp.width != targetSize || lp.height != targetSize)) {
            lp.width = targetSize;
            lp.height = targetSize;
            h.coverClipBox.setLayoutParams(lp);
        }
        h.coverClipBox.setCornerRadiusDp(isChannelCard ? 26f : 6f);
    }

    private void bindArtwork(
            ViewHolder h,
            YouTubeResolver.SearchItem item,
            String vid,
            boolean isChannelCard,
            boolean isOfflineVideo,
            boolean isOfflineAudio) {
        if (vid != null && !isOfflineVideo && !isOfflineAudio && !isChannelCard && listener != null) {
            if (h.layoutFallback != null) h.layoutFallback.setVisibility(View.GONE);
            if (h.imgThumb != null) {
                Object prevTag = h.imgThumb.getTag();
                if (prevTag != null && !vid.equals(prevTag)) {
                    h.imgThumb.setImageDrawable(null);
                }
                h.imgThumb.setVisibility(View.VISIBLE);
                h.imgThumb.setTag(vid);
                listener.bindThumbnail(vid, h.imgThumb);
            }
            return;
        }

        if (h.imgThumb != null) {
            h.imgThumb.setTag(null);
            h.imgThumb.setImageDrawable(null);
            h.imgThumb.setVisibility(View.GONE);
        }
        if (h.layoutFallback != null) {
            h.layoutFallback.setVisibility(View.VISIBLE);
        }
        if (h.imgFallbackIcon == null || h.txtFallbackLabel == null) return;

        if (isChannelCard) {
            h.imgFallbackIcon.setImageDrawable(getCachedAvatar(item.author));
            h.txtFallbackLabel.setVisibility(View.GONE);
        } else if (isOfflineAudio) {
            h.imgFallbackIcon.setImageDrawable(localAudioBadge);
            h.txtFallbackLabel.setVisibility(View.VISIBLE);
            h.txtFallbackLabel.setText("Nhạc xe");
        } else if (isOfflineVideo) {
            h.imgFallbackIcon.setImageDrawable(localVideoBadge);
            h.txtFallbackLabel.setVisibility(View.VISIBLE);
            h.txtFallbackLabel.setText("Video xe");
        } else {
            h.imgFallbackIcon.setImageDrawable(searchBadge);
            h.txtFallbackLabel.setVisibility(View.GONE);
        }
    }

    private void bindWaveform(
            ViewHolder h,
            YouTubeResolver.SearchItem item,
            final String vid,
            boolean compactRow,
            boolean isNowPlaying,
            String durationBadge) {
        if (h.frameWave == null || h.waveView == null) return;
        if (compactRow) {
            h.frameWave.setVisibility(View.GONE);
            h.waveView.setOnSeekListener(null);
            return;
        }

        h.frameWave.setVisibility(View.VISIBLE);
        h.waveView.setTrackSeed((item.title != null ? item.title : "") + "|" + (item.author != null ? item.author : ""));
        h.waveView.setActiveTrack(isNowPlaying);
        int permille = 0;
        if (isNowPlaying) {
            if (extraListener != null && vid != null) {
                permille = Math.max(0, Math.min(1000, extraListener.getActiveProgressPermille(vid)));
            } else {
                permille = 380;
            }
        }
        h.waveView.setProgressPermille(permille);

        if (isNowPlaying && extraListener != null && vid != null) {
            h.waveView.setOnSeekListener(p -> extraListener.onSeekPermille(vid, p));
        } else {
            h.waveView.setOnSeekListener(null);
        }

        if (h.txtDuration != null) {
            if (durationBadge.isEmpty()) {
                h.txtDuration.setVisibility(View.GONE);
            } else {
                h.txtDuration.setVisibility(View.VISIBLE);
                h.txtDuration.setText(durationBadge);
                h.txtDuration.setTextColor(isNowPlaying ? COLOR_SC_ORANGE : 0xFFF0F2F5);
            }
        }
    }

    private void bindActionRow(
            ViewHolder h,
            final YouTubeResolver.SearchItem item,
            final int position,
            String vid,
            boolean isChannelCard,
            boolean isOfflineVideo,
            boolean isOfflineAudio,
            boolean isKeywordRow,
            CardDisplayMeta meta) {
        if (h.rowActions == null) return;
        if (isKeywordRow) {
            h.rowActions.setVisibility(View.GONE);
            return;
        }
        h.rowActions.setVisibility(View.VISIBLE);

        boolean canOnlineActions = !isChannelCard && !isOfflineVideo && !isOfflineAudio;
        if (h.btnFav != null) {
            if (canOnlineActions) {
                h.btnFav.setVisibility(View.VISIBLE);
                boolean fav = listener != null && listener.isFavorite(vid);
                h.btnFav.setBackgroundDrawable(fav ? h.favBgActive : h.favBgIdle);
                h.btnFav.setImageDrawable(fav ? heartFilledIcon : heartOutlineIcon);
                h.btnFav.setOnClickListener(v -> {
                    if (listener != null) listener.onFavoriteToggled(item);
                });
            } else {
                h.btnFav.setVisibility(View.GONE);
                h.btnFav.setOnClickListener(null);
            }
        }
        if (h.btnDownload != null) {
            if (canOnlineActions) {
                h.btnDownload.setVisibility(View.VISIBLE);
                h.btnDownload.setOnClickListener(v -> {
                    if (listener != null) listener.onDownloadClicked(item);
                });
            } else {
                h.btnDownload.setVisibility(View.GONE);
                h.btnDownload.setOnClickListener(null);
            }
        }
        if (h.btnPlayNext != null) {
            if (canOnlineActions || ((isOfflineVideo || isOfflineAudio) && extraListener != null)) {
                h.btnPlayNext.setVisibility(View.VISIBLE);
                h.btnPlayNext.setOnClickListener(v -> {
                    if (extraListener != null) {
                        extraListener.onPlayNext(item, position);
                    } else if (listener != null) {
                        listener.onMoreActions(item, position);
                    }
                });
            } else {
                h.btnPlayNext.setVisibility(View.GONE);
                h.btnPlayNext.setOnClickListener(null);
            }
        }
        if (h.btnQueue != null) {
            if (canOnlineActions) {
                h.btnQueue.setVisibility(View.VISIBLE);
                h.btnQueue.setOnClickListener(v -> {
                    if (extraListener != null) {
                        extraListener.onAddToPlaylist(item, position);
                    } else if (listener != null) {
                        listener.onMoreActions(item, position);
                    }
                });
            } else {
                h.btnQueue.setVisibility(View.GONE);
                h.btnQueue.setOnClickListener(null);
            }
        }
        if (h.btnMore != null) {
            if (!isOfflineVideo && !isOfflineAudio) {
                h.btnMore.setVisibility(View.VISIBLE);
                h.btnMore.setOnClickListener(v -> {
                    if (listener != null) listener.onMoreActions(item, position);
                });
            } else {
                h.btnMore.setVisibility(View.GONE);
                h.btnMore.setOnClickListener(null);
            }
        }
        if (h.imgStatIcon != null) {
            h.imgStatIcon.setVisibility(meta.showPlayStatIcon ? View.VISIBLE : View.GONE);
        }
        if (h.txtStats != null) {
            if (meta.statsLabel.isEmpty()) {
                h.txtStats.setVisibility(View.GONE);
                h.txtStats.setText("");
            } else {
                h.txtStats.setVisibility(View.VISIBLE);
                h.txtStats.setText(meta.statsLabel);
            }
        }
    }

    static CardDisplayMeta resolveCardMeta(YouTubeResolver.SearchItem item, boolean isNowPlaying) {
        String pub = item.publishedText != null ? item.publishedText.trim() : "";
        boolean isChannelCard = pub.startsWith(CHANNEL_CARD_PREFIX);
        boolean isFollowedChannel = pub.contains("|followed");
        boolean isOfflineVideo = pub.startsWith("VIDEO");
        boolean isOfflineAudio = pub.startsWith("NHẠC");
        String vid = YouTubeResolver.extractVideoId(item.videoId);
        boolean isKeywordRow = !isChannelCard && !isOfflineVideo && !isOfflineAudio && (vid == null || vid.isEmpty());

        String cleanAuthor = YouTubeLibraryStore.sanitizeChannelName(item.author);
        if (isChannelCard) {
            String sub = isFollowedChannel ? "Kênh đang theo dõi • Chạm để xem video" : "Kênh gần đây • Chạm để truy cập";
            String stats = isFollowedChannel ? "✓ Đang theo dõi" : "Mở kênh";
            return new CardDisplayMeta(sub, "", "", stats, false);
        }
        if (isKeywordRow) {
            String sub = !cleanAuthor.isEmpty() ? cleanAuthor : (item.author != null && !item.author.trim().isEmpty() ? item.author.trim() : "Từ khóa tìm kiếm");
            return new CardDisplayMeta(sub, "Chạm để tìm", "", "", false);
        }
        if (isOfflineVideo || isOfflineAudio) {
            String sub = !cleanAuthor.isEmpty() ? cleanAuthor
                    : (item.author != null && !item.author.trim().isEmpty() ? item.author.trim() : (isOfflineVideo ? "Video trên xe" : "Nhạc trên xe"));
            String dur = (item.durationText != null && !item.durationText.trim().isEmpty())
                    ? item.durationText.trim()
                    : (isOfflineVideo ? "VIDEO" : "AUDIO");
            return new CardDisplayMeta(sub, "Trên xe", dur, isOfflineVideo ? "Video xe" : "Nhạc xe", false);
        }

        String channelLabel = !cleanAuthor.isEmpty() ? cleanAuthor
                : (item.author != null && !item.author.trim().isEmpty() ? item.author.trim() : "YouTube");

        String views = item.viewCountText != null ? item.viewCountText.trim() : "";
        String dateLabel = pub;
        if (views.isEmpty() && (dateLabel.contains("•") || dateLabel.contains("·"))) {
            String[] split = YouTubeResolver.splitLockupViewsAndDate(dateLabel);
            if (!split[0].isEmpty()) {
                views = split[0];
                dateLabel = split[1];
            }
        }
        if (dateLabel.startsWith("Đã nghe •")) {
            dateLabel = "Đã nghe";
        }

        String durBadge;
        if (item.durationText != null && !item.durationText.trim().isEmpty()
                && !"YouTube".equalsIgnoreCase(item.durationText.trim())) {
            durBadge = item.durationText.trim();
        } else if (isNowPlaying) {
            durBadge = "Đang phát";
        } else {
            durBadge = "Audio";
        }

        String statsLabel;
        boolean showPlayIcon;
        if (!views.isEmpty()) {
            statsLabel = views;
            showPlayIcon = true;
        } else if (isNowPlaying) {
            statsLabel = "Đang phát";
            showPlayIcon = true;
        } else {
            statsLabel = "Audio";
            showPlayIcon = false;
        }

        return new CardDisplayMeta(channelLabel, dateLabel, durBadge, statsLabel, showPlayIcon);
    }

    private Drawable getCachedAvatar(String author) {
        String key = author != null ? author.trim() : "YT";
        Drawable cached = avatarCache.get(key);
        if (cached == null) {
            cached = CarPlayIcons.createChannelAvatarDrawable(context, key, 40);
            if (avatarCache.size() > 64) avatarCache.clear();
            avatarCache.put(key, cached);
        }
        return cached;
    }
}
