package com.car.kitkatlauncher;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewStub;
import android.view.animation.TranslateAnimation;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.DefaultLoadControl;
import com.google.android.exoplayer2.DefaultRenderersFactory;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.audio.AudioAttributes;
import com.google.android.exoplayer2.mediacodec.MediaCodecDecoderException;
import com.google.android.exoplayer2.mediacodec.MediaCodecInfo;
import com.google.android.exoplayer2.mediacodec.MediaCodecRenderer;
import com.google.android.exoplayer2.mediacodec.MediaCodecSelector;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.MergingMediaSource;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.google.android.exoplayer2.source.hls.HlsMediaSource;
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DefaultAllocator;
import com.google.android.exoplayer2.upstream.DefaultDataSource;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.google.android.exoplayer2.util.MimeTypes;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity implements SettingsModalHelper.RouteSettingsBridge {

    public static final String PREFS_NAME = "carplay_prefs";
    public static final String KEY_AUTO_START_BOOT = "auto_start_boot";
    private static final String KEY_WALLPAPER_THEME = "wallpaper_theme";
    private static final String KEY_WALLPAPER_DARK = "wallpaper_dark_variant";
    private static final String KEY_RIGHT_PANEL_VISIBLE = "right_panel_visible_v1";
    private static final String KEY_RIGHT_TAB_TELEMETRY = "right_tab_telemetry_visible_v1";
    private static final String KEY_RIGHT_TAB_PLAYER = "right_tab_player_visible_v1";
    private static final String KEY_PREFERRED_QUALITY_H = "preferred_quality_h";
    private static final String KEY_COMPAT_DECODER_TIER = "compat_decoder_tier";
    private static final String KEY_AUDIO_ONLY_MODE = "audio_only_mode";
    private static final String KEY_AUDIO_ONLY_MIGRATED_127 = "audio_only_v127_set";
    private static final String KEY_RANDOM_NEXT = "random_next_enabled";
    private static final String KEY_RESIZE_MODE_IDX = "resize_mode_idx";
    private static final String KEY_BG_AUDIO = "background_audio_enabled";
    private static final String KEY_BT_PARALLEL_AUDIO = "bt_parallel_audio_enabled";
    private static final String KEY_MAP_DARK = "map_dark_style";
    private static final String KEY_MAP_3D = "map_3d_mode";
    private static final String KEY_MAP_HEADING_UP = "map_heading_up";
    private static final String KEY_VOICE_NAV = "voice_nav_enabled";
    private static final String KEY_OVERSPEED_VOICE = "overspeed_voice_enabled_v1";
    private static final String KEY_VIETMAP_ALERT_VOICE = "vietmap_camera_limit_voice_v1";
    private static final String KEY_VOICE_PROFILE = "voice_nav_region_profile_v1";
    public static final String KEY_VIRTUAL_NAV_ENABLED = "virtual_nav_left_enabled";
    public static final String EXTRA_OPEN_APP_GRID = "open_app_grid";
    private static final String KEY_REMOTE_MODE = "remote_connect_mode";
    private static final String KEY_IN_APP_BUBBLE = "in_app_speed_bubble";
    public static final String KEY_SYS_SPEED_BUBBLE = "sys_speed_bubble";
    public static final String KEY_GPS_SPEED_OFFSET = "gps_speed_offset_kmh";
    private static final String KEY_GPS_LAG_REDUCTION = "gps_lag_reduction_enabled";
    private static final String KEY_GPS_DENOISE = "gps_denoise_enabled";
    private static final String KEY_GPS_TRACK_HISTORY = "gps_track_history_enabled";
    private static final String KEY_SHOW_SPEED_GAUGE = "show_speed_gauge";
    private static final String KEY_SHOW_TRIP_STATS = "show_trip_stats";
    private static final String KEY_BUBBLE_TX = "map_speed_bubble_tx";
    private static final String KEY_BUBBLE_TY = "map_speed_bubble_ty";
    private static final String KEY_RECENT_DESTS = "recent_route_dests";
    private static final String KEY_SAVED_HOME_PLACE = "saved_home_place";
    private static final String KEY_SAVED_WORK_PLACE = "saved_work_place";
    private static final String KEY_YT_SEARCH_HISTORY = "yt_search_history";
    private static final String KEY_YT_PLAY_HISTORY = "yt_play_history";
    private static final int HISTORY_TAB_RESULTS = 0;
    private static final int HISTORY_TAB_PLAYED = 1;
    private static final int HISTORY_TAB_SEARCHES = 2;
    private static final int HISTORY_TAB_LOCAL = 3;

    private static final int YT_NAV_HOME = 0;
    private static final int YT_NAV_HISTORY = 1;
    private static final int YT_NAV_PLAYLISTS = 2;
    private static final int YT_NAV_FAVORITES = 3;
    private static final int YT_NAV_CHANNELS = 4;
    private static final int YT_NAV_LOCAL = 5;
    private static final int DOCK_ICON_SIZE_DP = 48;
    private volatile String cachedYtHistoryJson = "{\"ok\":true,\"results\":[],\"played\":[],\"searches\":[]}";
    private static volatile boolean launcherRunning = false;
    private static volatile boolean launcherVisible = false;
    private static volatile MainActivity activeInstance;

    public static boolean isLauncherRunning() {
        return launcherRunning;
    }

    public static boolean tryDispatchVirtualBack() {
        MainActivity inst = activeInstance;
        if (launcherVisible && inst != null && !inst.isFinishing()) {
            inst.runOnUiThread(() -> {
                if (!SettingsModalHelper.dismissActiveIfShowing()) {
                    inst.onBackPressed();
                }
            });
            return true;
        }
        return false;
    }

    private LocationManager locationManager;
    private AudioManager audioManager;
    private ConnectivityManager connectivityManager;
    private WifiManager wifiManager;

    private CarPlayWallpaperView wallpaperView;
    private CarPlaySignalView signalStatusView;

    private TextView txtClock;
    private CarSpeedGaugeView carSpeedGauge;
    private View colTripLeft;
    private View colTripRight;
    private TextView txtTripDist;
    private TextView txtTodayDist;
    private TextView txtDriveTime;
    private TextView txtAvgSpeed;
    private TextView txtGpsStatus;
    private TextView txtRemoteHint;
    private TextView txtVideoStatus;
    private TextView txtResultsHeader;
    private TextView txtNowPlayingTitle;
    private TextView txtNowPlayingSub;
    private TextView txtTimeCur;
    private TextView txtTimeDur;
    private TextView txtSheetUrls;
    private TextView txtSheetNetworkStatus;
    private TextView txtSheetPortHint;
    private TextView txtSheetQrEmpty;
    private TextView txtSheetQrCaption;
    private TextView txtSheetGuide;
    private View dotSheetRemote;
    private ImageView imgSheetQr;
    private Button btnSheetSwitchIp;
    private Button btnSheetRefreshIp;
    private Button btnSheetModeWifi;
    private Button btnSheetModeHotspot;
    private Button btnSheetModeAction;
    private Button btnSheetEditHotspot;
    private Button btnSheetMirrorApp;

    private EditText edtVideoId;
    private ProgressBar progressVideo;
    private SeekBar progressNowPlaying;
    private boolean isUserSeekingNowPlaying = false;
    private View dotGps;
    private View dotVideo;
    private View dockPanel;
    private FrameLayout dockResizeHandle;
    private LinearLayout dockItemsContainer;
    private View cardMedia;
    private RoundedClipFrameLayout cardMap;
    private View layoutMediaTopBar;
    private View btnMediaPaneDragGrip;
    private View btnMapPaneDragGrip;
    private ImageView imgMediaPaneGrip;
    private ImageView imgMediaPaneSwap;
    private ImageView imgMapPaneGrip;
    private ImageView imgMapPaneSwap;
    private TextView txtDualSplitBadge;
    private View layoutDualDropOverlay;
    private TextView txtDropZoneLeft;
    private TextView txtDropZoneRight;
    private View rightWidgetsColumn;
    private View telemetryCard;
    private View cardNowPlaying;
    private FrameLayout spacerCards;
    private FrameLayout spacerRightCards;
    private View searchBar;
    private View layoutDashboard;
    private View layoutAppGrid;
    private LinearLayout layoutWallpaperPicker;
    private View layoutIdleWelcome;
    private View layoutAudioStage;
    private View layoutSearchResults;
    private View layoutRemoteSheet;
    private TextView txtWelcomeFeedHeader;
    private GridView gridYtHomeFeed;
    private final List<YouTubeResolver.SearchItem> welcomeFeedItems = new ArrayList<>();
    private final List<YouTubeResolver.SearchItem> ytHomeLoadedItems = new ArrayList<>();
    private final List<YouTubeResolver.SearchItem> openChannelVideos = new ArrayList<>();
    private YouTubeCardAdapter welcomeFeedAdapter;
    private YouTubeLibraryStore ytLibrary;
    private int activeYtNavTab = YT_NAV_HOME;
    private String selectedHomeTopicQuery = "";
    private String selectedPlaylistId = "";
    private String openChannelId = "";
    private String openChannelName = "";
    private boolean ytHomeLoading = false;
    private boolean ytHomeFeedDirty = false;
    private boolean ytHomePersonalizedRefreshed = false;
    private boolean ytHomeFeedFailed = false;
    private int ytHomeFeedRetries = 0;
    private boolean cameFromSearchResults = false;
    private boolean returnToAudioStageOnChannelBack = false;
    private final List<Integer> ytTabBackStack = new ArrayList<>();
    private int ytFeedSeq = 0;
    private ImageView btnMediaBack;
    private ImageView imgTopYtLogo;
    private ImageView btnYtTopHome;
    private ImageView imgNavYtLogo;
    private View btnYtNavHome;
    private View btnYtNavHistory;
    private View btnYtNavPlaylists;
    private View btnYtNavFavorites;
    private View btnYtNavChannels;
    private View btnYtNavLocal;
    private TextView txtYtNavYouHeader;
    private ImageView imgYtNavHome;
    private ImageView imgYtNavHistory;
    private ImageView imgYtNavPlaylist;
    private ImageView imgYtNavFavorite;
    private ImageView imgYtNavChannel;
    private ImageView imgYtNavLocal;
    private TextView txtYtNavHome;
    private TextView txtYtNavHistory;
    private TextView txtYtNavPlaylists;
    private TextView txtYtNavFavorites;
    private TextView txtYtNavChannels;
    private TextView txtYtNavLocal;
    private Button btnYtActionPrimary;
    private Button btnYtActionSecondary;
    private View cardYtUpNext;
    private TextView txtUpNextEyebrow;
    private TextView txtUpNextTitle;
    private TextView txtUpNextSub;
    private ImageView btnUpNextPlay;
    private TextView txtAudioStageTitle;
    private TextView txtAudioStageSub;
    private VinylRecordView vinylAudioStage;
    private TextView txtStageTimeCur;
    private TextView txtStageTimeDur;
    private SeekBar progressAudioStage;
    private ImageView btnStagePrev;
    private ImageView btnStageRew;
    private ImageView btnStagePlayPause;
    private ImageView btnStageFwd;
    private ImageView btnStageNext;
    private ImageView btnAudioRandomToggle;
    private ImageView btnAudioOpenList;
    private ImageView btnAudioHistory;
    private ImageView btnAudioFavorite;
    private ImageView btnAudioDownloadUsb;
    private ImageView btnAudioChannel;
    private Button btnAudioTryVideo;
    private HorizontalScrollView scrollWelcomeSearchHistory;
    private LinearLayout layoutWelcomeSearchChips;
    private Button btnTabResults;
    private Button btnTabPlayed;
    private Button btnTabSearches;
    private Button btnTabLocal;
    private Button btnClearHistory;
    private Button btnBackToAudioStage;

    private final List<String> customDockKeys = new ArrayList<>();
    private final List<ImageView> dockItemViews = new ArrayList<>();
    private int dockWidthDp = DockCustomizer.DEFAULT_DOCK_WIDTH_DP;
    private int lastAppliedDockDrawableDp = -1;
    private float splitLeftRatio = SplitLayoutHelper.DEFAULT_LEFT_RATIO;
    private float splitRightTopRatio = SplitLayoutHelper.DEFAULT_RIGHT_TOP_RATIO;
    private float splitDualLeftRatio = SplitLayoutHelper.DEFAULT_DUAL_RATIO;
    private boolean dualAppMode = false;
    private int dualAppOrder = SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT;
    private View btnDashOpenMap;
    private ImageView btnCarPlayHome;
    private Button btnToggleRightPanel;
    private Button btnRightPanelHide;
    private Button btnRightPlayerHide;
    private Button btnMapToggleRight;
    private ImageView btnMapFullscreen;
    private boolean rightPanelVisible = true;
    private boolean showRightTelemetryTab = true;
    private boolean showRightPlayerTab = true;
    private boolean wallpaperDarkVariant = true;
    private int cockpitThemeId = CockpitThemeEngine.DEFAULT_THEME;
    private boolean isShowingWallpaperPicker = false;
    private boolean wallpaperReturnToGrid = false;
    private ImageView btnDashPrev;
    private ImageView btnDashRew;
    private ImageView btnDashPlayPause;
    private OvertoneWaveformView waveNowPlaying;
    private View layoutRightSoloArt;
    private VinylRecordView vinylRightSolo;
    private View spacerNpMid;
    private View spacerNpBottom;
    private ImageView btnDashFwd;
    private ImageView btnDashNext;

    private GridView gridSearchResults;
    private FrameLayout carPlayGridStage;
    private FrameLayout webFullscreenContainer;
    private LinearLayout layoutPageDots;
    private WebView youtubeWebView;
    private TextView txtSeekBadge;
    private Button btnQuality;
    private Button btnAspect;
    private Button btnPlayerMode;
    private Button btnSortMode;
    private ImageView btnShowResults;
    private ImageView btnYtDownloadUsb;
    private Button btnPagePrev;
    private Button btnPageNext;
    private Button btnGridReorder;
    private Button btnGridResetOrder;
    private TextView txtGridReorderBanner;
    private Button btnYtOverlaySettings;
    private TextView txtYtOverlayMeta;
    private View btnYtPrev;
    private View btnYtNext;

    private View webCustomView;
    private WebChromeClient.CustomViewCallback webCustomCallback;

    private Drawable iconPlay;
    private Drawable iconPause;
    private Drawable iconDashPlayWhite;
    private Drawable iconDashPauseWhite;
    private Drawable iconUpNextPlayDark;
    private Drawable iconUpNextPauseDark;
    private Drawable iconShuffleOn;
    private Drawable iconShuffleOff;
    private Drawable iconFavOn;
    private Drawable iconFavOff;
    private Drawable iconTopDownloadIdle;
    private Drawable iconTopDownloadBusy;
    private Drawable iconStageDownloadIdle;
    private Drawable iconStageDownloadBusy;
    private OkHttpClient sharedHttpClient;
    private String lastArtworkLoadedVideoId = "";
    /** Giới hạn theo dung lượng (tối đa 4 MB) thay vì số ảnh, để không chiếm RAM của phần phát nhạc. */
    private final LruCache<String, Bitmap> ytThumbCache = new LruCache<String, Bitmap>(
            (int) Math.min(4L * 1024L * 1024L, Runtime.getRuntime().maxMemory() / 16L)) {
        @Override
        protected int sizeOf(String key, Bitmap bmp) {
            return bmp.getRowBytes() * bmp.getHeight();
        }
    };
    private volatile ThumbDiskCache thumbDiskCache;
    private final Set<String> ytThumbInFlight = Collections.synchronizedSet(new HashSet<>());
    private final java.util.Map<String, List<java.lang.ref.WeakReference<ImageView>>> ytThumbWaiters = new java.util.HashMap<>();
    private final ExecutorService thumbExecutor = CarThreads.pool("thumb", 2, CarThreads.CAN_WAIT);
    /** Tra tên đường và giới hạn tốc độ quanh xe. */
    private final ExecutorService roadInfoExecutor = CarThreads.pool("road-info", 1, CarThreads.CAN_WAIT);
    /** Hỏi hệ thống về Wi-Fi, sóng, địa chỉ mạng: có lúc trả lời rất chậm nên không hỏi trên luồng giao diện. */
    private final ExecutorService statusExecutor = CarThreads.pool("status", 1, CarThreads.CAN_WAIT);
    private final java.util.concurrent.atomic.AtomicBoolean statusReadQueued =
            new java.util.concurrent.atomic.AtomicBoolean();
    private Drawable iconFsEnter;
    private Drawable iconFsExit;
    private Drawable iconHomeGrid;
    private Drawable iconHomeDash;

    private ExoPlayer player;
    private PlayerView playerView;
    private PlayerView playerViewTexture;
    private Player.Listener exoPlayerListener;
    private GestureDetector exoDoubleTapDetector;
    private OkHttp3DataSource.Factory httpDataSourceFactory;
    private YouTubeResolver ytResolver;
    private RouteResolver routeResolver;
    private OfflineMapStore offlineMapStore;
    private OfflineVectorTileProvider offlineVectorTileProvider;
    private OfflinePlaceIndex offlinePlaceIndex;
    private OfflineRouterEngine offlineRouterEngine;
    private CarHotspotHelper carHotspotHelper;
    private RemoteServer remoteServer;
    private int activeRemoteMode = 0; // 0=iPhone Hotspot/Wi-Fi, 1=Car Hotspot
    private boolean hotspotShowWebQr = false;
    private volatile RemoteServer.StatusSnapshot latestSnapshot = new RemoteServer.StatusSnapshot();
    private volatile int latestSpeedKmh = 0;
    private volatile List<RouteResolver.RouteData> candidateRoutes = Collections.emptyList();
    private volatile int selectedRouteIndex = 0;
    private volatile RouteResolver.RouteData activeRoute;
    private final GpsStabilizer gpsStabilizer = new GpsStabilizer();
    private final TripTelemetryTracker tripTracker = new TripTelemetryTracker();
    private boolean telemetryDirty = false;
    private volatile boolean gpsStaleUiActive = false;
    private String lastGpsUiText = "";
    private int lastGpsDotState = -1; // 0=red, 1=amber, 2=green
    private volatile boolean hasLastGpsFix = false;
    private volatile boolean hasCarBearing = false;
    private volatile double lastCarLat = 0.0;
    private volatile double lastCarLon = 0.0;
    private volatile float lastCarBearing = 0f;

    private View layoutHudNavCenter;
    private View layoutRouteExpanded;
    private View layoutMapSearchPill;
    private ImageView imgMapSearchPin;
    private View layoutMapTurnCard;
    private View layoutMapLeftHudStack;
    private View layoutMapTopBanner;
    private View layoutMapThenPill;
    private TextView txtMapThenText;
    private SpeedSignGaugeView mapSpeedSignGauge;
    private View layoutMapZoomCapsule;
    private View layoutMapBottomCard;
    private View layoutMapTypePopover;
    private View layoutMapStepsSheet;
    private ListView listMapStepsSheet;
    private Button btnMapStepsToggle;
    private Button btnMapLayerPopover;
    private Button btnPopMapStandard;
    private Button btnPopMapDark;
    private Button btnPopMapSatellite;
    private Button btnPopMapTraffic;
    private Button btnPopMapDayDeep;
    private Button btnPopMapDaySoft;
    private Button btnPopMapDayBright;
    private android.widget.ProgressBar progressMapRouteBar;
    private View layoutMapCurrentRoad;
    private TextView txtMapRoadName;
    private TextView txtMapRoadSub;
    private TextView txtMapSpeedLimitBadge;
    private TextView txtMapNowTitle;
    private SeekBar progressMapMusicBar;
    private TextView txtMapMusicTime;
    private ImageView btnMapMusicPlayPause;
    private ImageView btnMapMusicPrev;
    private ImageView btnMapMusicNext;
    private ImageView imgMapMusicCover;
    private boolean isUserSeekingMapMusic = false;
    private int lastAdaptMapW = -1;
    private int lastAdaptMapH = -1;
    private Drawable iconMapPlayDark;
    private Drawable iconMapPauseDark;
    private Drawable iconMapDefaultCover;
    private View layoutMapRoutePickerPanel;
    private Button btnPickerBack;
    private Button btnPickerEditDest;
    private TextView txtPickerOrigin;
    private TextView txtPickerDest;
    private TextView txtPickerRouteCount;
    private LinearLayout containerPickerRouteCards;
    private TextView txtPickerOverviewDist;
    private TextView txtPickerOverviewTime;
    private TextView txtPickerOverviewRoads;
    private LinearLayout layoutPickerFilterChips;
    private Button btnPickerGoogleMaps;
    private View scrollMapBottomActions;
    private Button btnPickerSteps;
    private Button btnPickerStartNav;
    private boolean routePreviewVisible = false;
    private CarPlayRouteView bigRouteView;
    private TextView txtMiniTurn;
    private TextView txtMiniRouteSummary;
    private TextView txtBigTurn;
    private TextView txtBigTurnArrow;
    private int activeBigTurnIconId = GoogleMapIcons.ICON_TURN_STRAIGHT;
    private TextView txtBigTurnDist;
    private TextView txtBigRouteSummary;
    private TextView txtBigRouteNextDist;
    private Button btnBgAudio;
    private Button btnBtMix;
    private Button btnFollowMode;
    private Button btnSwitchRoute;
    private Button btnMiniSwitchRoute;
    private Button btnCancelRouteInMap;
    private ImageView btnMapSettings;
    private ImageView btnMapMute;
    private ImageView btnMapCompass;
    private Button btnMapZoomIn;
    private Button btnMapZoomOut;
    private Button btnMap3D;
    private Button btnMapTheme;
    private Button btnRecenterCar;
    private Button btnSimulateRoute;
    private LinearLayout kbLeftSlot;
    private LinearLayout kbRightSlot;
    private ImageView btnKeyboardMode;
    private OneSideKeyboardHelper oneSideKeyboard;
    private boolean sideKeyboardVisible = false;
    private Button btnPlay;
    private ImageView imgSearchGlyph;
    private View layoutMapSearchResults;
    private TextView txtMapSearchHeader;
    private ListView listMapSearchResults;
    private final List<RouteResolver.PlaceResult> mapBarSearchItems = new ArrayList<>();
    private final java.util.Set<String> mapRecentKeys = new java.util.HashSet<>();
    private ArrayAdapter<RouteResolver.PlaceResult> mapBarSearchAdapter;
    private boolean searchBarInMapMode = false;
    private String ytSearchDraft = "";
    private String mapSearchDraft = "";
    private int mapBarSuggestSeq = 0;
    private Runnable pendingMapBarSuggest;
    private View layoutYtSuggestResults;
    private TextView txtYtSuggestHeader;
    private ListView listYtSuggestResults;
    private final List<String> ytSuggestItems = new ArrayList<>();
    private ArrayAdapter<String> ytSuggestAdapter;
    private int ytSuggestSeq = 0;
    private Runnable pendingYtSuggest;
    private boolean suppressYtSuggestOnce = false;
    private static final String[] LOCAL_YT_POPULAR_KEYWORDS = new String[]{
            "nhạc remix tiktok mới nhất",
            "nhạc trẻ remix 2026",
            "sơn tùng m-tp",
            "bolero trữ tình hay nhất",
            "lệ quyên bolero",
            "nhạc chill lofi việt",
            "nhạc miền tây remix",
            "nhạc sàn vinahouse cực mạnh",
            "liên khúc nhạc vàng bất hủ",
            "bích phương",
            "đen vâu",
            "hoàng thùy linh",
            "mỹ tâm",
            "đàm vĩnh hưng",
            "tăng duy tân",
            "hieuthuhai",
            "mono",
            "nhạc không lời thư giãn lái xe",
            "karaoke nhạc trẻ",
            "karaoke bolero"
    };
    private SpeedBubbleView speedBubbleView;

    private final List<YouTubeResolver.SearchItem> currentResults = new ArrayList<>();
    private final List<YouTubeResolver.SearchItem> visibleListItems = new ArrayList<>();
    private final List<String> searchHistory = new ArrayList<>();
    private final List<LocalMediaRepository.LocalMediaItem> localMediaItems = new ArrayList<>();
    private boolean localMediaScanning = false;
    private boolean localMediaScannedOnce = false;
    private boolean playingLocalPlaylist = false;
    private int currentLocalIndex = -1;
    private DataSource.Factory playbackDataSourceFactory;
    private int activeSearchPanelTab = HISTORY_TAB_RESULTS;
    private final List<CarPlayTile> gridTiles = new ArrayList<>();
    private final List<CarPlayTile> defaultOrderGridTiles = new ArrayList<>();
    private int preferredGridIconDp = AppGridOrderHelper.DEFAULT_GRID_ICON_DP;
    private int lastRenderedGridIconDp = -1;
    private boolean gridReorderMode = false;
    private int gridSelectedSwapIndex = -1;
    private YouTubeCardAdapter searchAdapter;

    private static final int GRID_COLS = 4;
    private static final int GRID_ROWS = 2;
    private static final int GRID_PAGE_SIZE = GRID_COLS * GRID_ROWS;
    private static final int REQ_LOCATION_PERM = 101;
    private static final int REQ_OVERLAY_PERM = 102;
    private static final int REQ_BT_PERM = 103;
    private static final int REQ_STORAGE_PERM = 104;
    private static final int REQ_OVERLAY_PERM_VIRTUAL_NAV = 105;
    private static final float[] SPEED_VALUES = new float[]{0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
    private static final String[] SPEED_LABELS = new String[]{"0.5x", "0.75x", "1.0x (Chuẩn)", "1.25x", "1.5x", "2.0x"};
    private static final String[] ASPECT_LABELS = new String[]{"Vừa", "Phóng to", "Tràn"};
    private static final int[] ASPECT_MODES = new int[]{
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FILL
    };

    private boolean isFullscreen = false;
    private boolean isShowingAppGrid = false;
    private boolean sortNewestFirst = false;
    private boolean askedLocationPermission = false;
    // Dùng ExoPlayer + luồng VISIONOS làm mặc định trên mọi máy (kể cả AC8227 Android 4.2.2)
    private boolean preferWebYouTube = false;
    private boolean webEngineActive = false;
    private boolean webEmbedLoaded = false;
    private boolean webFallbackMobileMode = false;
    private boolean webAudioOnlyMode = false;
    private boolean webAudioFallbackAttempted = false;
    /*
     * Luôn phát YouTube dạng CHỈ ÂM THANH (ExoPlayer AAC/Audio + Đĩa than Vinyl):
     * Tuyệt đối KHÔNG BAO GIỜ mở WebView hay bật surface Video dưới mọi tình huống
     * (kể cả mất mạng, lỗi TLS, lỗi link hay lỗi giải mã trên mọi đời Android).
     */
    private static final boolean HIDDEN_WEB_AUDIO_SUPPORTED = false;
    private Runnable pendingNextTrackPrewarm;
    /** Số bài lỗi liên tiếp tối đa được tự chuyển trước khi dừng lại báo lỗi. */
    private static final int MAX_AUTO_SKIP_FAILED_TRACKS = 3;
    /** YouTube từ chối: thử lại chừng này lần, khoảng bốn phút, rồi mới báo cho người lái. */
    private static final int MAX_REFUSED_RETRIES = 8;
    /** Một bài bị ngắt giữa chừng thì đổi cách lấy nhạc tối đa chừng này lần liên tiếp rồi mới chuyển bài. */
    private static final int MAX_STREAM_SWITCHES = 6;
    private int consecutiveFailedTracks = 0;
    private String lastAudioErrorDetail = "";
    private boolean webIsPlaying = false;
    private boolean webUserPaused = false;
    private boolean webGestureAttempted = false;
    private long trackPlayRequestedMs = 0L;
    private boolean trackConfirmedAdvancing = false;
    private long webPositionMs = 0L;
    private long webDurationMs = 0L;
    private String activeWebVideoId = "";
    private String queuedNextVideoId = "";
    private String lastCardHighlightVid = "";
    private boolean lastCardHighlightPlaying = false;
    private int speedIndex = 2; // 1.0x
    private int preferredQualityHeight = 480;
    private int resizeModeIndex = 0;
    private static final int COMPAT_TIER_DEFAULT = 0;
    private static final int COMPAT_TIER_SW_SURFACE = 1;
    private static final int COMPAT_TIER_SW_TEXTURE = 2;
    private static final int COMPAT_TIER_HLS_TEXTURE = 3;
    private static final int COMPAT_TIER_AUDIO_OR_WEB = 4;

    private YouTubeResolver.StreamResult currentStreamResult;
    private String currentActiveQualityLabel = "480p";
    private String currentActiveVideoUrl = "";
    private int preferredCompatTier = COMPAT_TIER_DEFAULT;
    private int activeCompatTier = COMPAT_TIER_DEFAULT;
    private int playerBuiltTier = -1;
    private boolean compatAudioOnlyActive = false;
    private boolean preferredAudioOnly = false;
    private boolean randomNextEnabled = true;
    private boolean preferRelatedRadioNext = false;
    private final List<String> recentPlayedVideoIds = new ArrayList<>();
    private final List<YouTubeResolver.SearchItem> playedTrackHistory = new ArrayList<>();
    private final Random shuffleRandom = new Random();
    private ComponentName mediaButtonComponent;
    private Object mediaSessionBridge;
    private boolean audioFocusGranted = false;
    private long lastMediaKeyTimeMs = 0L;
    private int lastMediaKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    private final PlaybackGuard playbackGuard = new PlaybackGuard();
    /** Số lần phải đổi cách lấy nhạc từ lúc bài này chạy êm gần nhất. */
    private int streamSwitches = 0;
    /** Trình phát đã được dựng lại một lần cho bài này. */
    private boolean playerRebuiltForTrack = false;
    /** Bài đã chọn và lấy sẵn link để phát ngay khi hết bài hiện tại. Rỗng là chưa chọn. */
    private String plannedNextVideoId = "";

    /** Bài đang chờ nối lại vì rớt mạng. Giữ cả sau khi thôi tự thử để bấm nút phát là chạy tiếp đúng chỗ. */
    private static final class PendingTrack {
        final String videoId;
        final String title;
        final String author;
        final long positionMs;

        PendingTrack(String videoId, String title, String author, long positionMs) {
            this.videoId = videoId;
            this.title = title;
            this.author = author;
            this.positionMs = positionMs;
        }
    }

    private PendingTrack pendingTrack;
    /** Lý do chưa nghe được nhạc, hiện dưới tên bài cho tới khi nhạc chạy. Rỗng là không có gì phải báo. */
    private String playbackNotice = "";
    /** Việc tìm / phát được bấm khi app vừa mở và YouTube chưa khởi động xong, sẽ tự làm khi xong. */
    private Runnable youTubeReadyAction;
    /** Bài đang nằm trong ExoPlayer, để biết vị trí phát hiện tại là của bài nào. */
    private String playerVideoId = "";
    private int selectedRemoteIpIndex = 0;
    private String lastRenderedQrUrl = "";
    private Bitmap lastRenderedQrBitmap;
    private boolean backgroundAudioEnabled = true;
    private boolean btParallelAudioEnabled = true;
    private BluetoothAudioMixHelper bluetoothAudioMixHelper;
    private boolean isRouteExpanded = false;
    private int activeStepIndex = 0;
    private boolean mapDarkStyle = false;
    private boolean map3DEnabled = true;
    private boolean mapHeadingUp = true;
    private boolean voiceNavEnabled = true;
    private boolean overspeedVoiceEnabled = true;
    private boolean vietmapAlertVoiceEnabled = true;
    private int voiceProfile = VoiceNavigator.DEFAULT_VOICE_PROFILE;
    private final MapDisplaySettings mapDisplaySettings = new MapDisplaySettings();
    private TrafficAlertStore trafficAlertStore;
    private final TrafficAlertStore.SpeedLimitStabilityFilter speedLimitStabilityFilter =
            new TrafficAlertStore.SpeedLimitStabilityFilter();
    private volatile String activeRoadName = "";
    private volatile String activeRoadSub = "";
    private volatile int activeSpeedLimitKmh = 0;
    private volatile boolean activeSpeedLimitVerified = false;
    private volatile String activeSpeedLimitSource = TrafficAlertStore.SOURCE_NONE;
    private volatile int activeCameraLimitKmh = 0;
    private volatile int activeNearestCameraDistM = -1;
    private long lastOverspeedAlertAtMs = 0L;
    private int lastOverspeedAlertLimit = 0;
    private long overspeedBelowLimitSinceMs = 0L;
    private int lastAnnouncedSpeedLimitKmh = 0;
    private long lastLimitVoiceAtMs = 0L;
    private long lastCameraVoiceAtMs = 0L;
    private double lastCameraAlertLat = Double.NaN;
    private double lastCameraAlertLon = Double.NaN;
    private long lastRoadLookupAtMs = 0L;
    private double lastRoadLookupLat = Double.NaN;
    private double lastRoadLookupLon = Double.NaN;
    private volatile boolean roadLookupInFlight = false;
    private boolean hasLastTurn = false;
    private double lastTurnLat = 0.0;
    private double lastTurnLon = 0.0;
    private boolean inAppSpeedBubbleEnabled = true;
    private boolean sysSpeedBubbleEnabled = false;
    private boolean virtualNavEnabled = false;
    private boolean showSpeedGaugeEnabled = true;
    private boolean showTripStatsEnabled = true;
    private int gpsSpeedOffsetKmh = 0;
    private boolean gpsLagReductionEnabled = true;
    private boolean gpsDenoiseEnabled = true;
    private boolean gpsTrackHistoryEnabled = true;
    private VoiceNavigator voiceNavigator;
    private int lastSpokenStepIndex = -1;
    private boolean lastSpokenCloseTurn = false;
    private long lastSpokenVoiceAtMs = 0L;
    private volatile boolean simulatingRoute = false;
    private int simPolyIdx = 0;
    private double simFrac = 0.0;
    private volatile double simLat = 0.0;
    private volatile double simLon = 0.0;
    private float simBearing = 0f;
    private int simSpeedKmh = 0;
    private int routeSessionGen = 0;
    private final AtomicInteger routeSearchIds = new AtomicInteger();
    /** Đã ra lệnh tìm đường nhưng chưa có đường nào để hiện. */
    private boolean routeSearchWaiting = false;
    /** Đang hiện đường tìm được, đồng thời vẫn tìm thêm lựa chọn. */
    private boolean routeSearchAddingMore = false;
    private boolean mapSearchLabelShort = false;
    private String shownPickerCards = "";
    private volatile boolean rerouteInProgress = false;
    private boolean lastRerouteFailed = false;
    private int lastRouteProjSegIdx = -1;
    private long lastRerouteAtMs = -60000L;
    private long lastRerouteVoiceMs = -60000L;
    private long offRouteFirstMs = 0L;
    private int offRouteConsecutiveFixes = 0;
    private double offRouteStartLat = 0.0;
    private double offRouteStartLon = 0.0;
    private boolean hasEnteredActiveRoute = false;
    private boolean viaStopCompleted = false;
    private int currentGridPage = 0;
    private int totalGridPages = 1;
    private int requestSeq = 0;
    private int currentPlayIndex = -1;
    private String currentTrackTitle = "Chưa phát bài hát nào";
    private String currentTrackSub = "Chọn kênh bên dưới hoặc tìm kiếm";
    private boolean ytDownloadInProgress = false;
    private int ytDownloadPercent = -1;
    private String ytDownloadTitle = "";
    private YouTubeResolver.SearchItem pendingUsbDownloadItem;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ReconnectScheduler.Timer retryTimer = new ReconnectScheduler.Timer() {
        @Override
        public void postDelayed(Runnable task, long delayMs) {
            mainHandler.postDelayed(task, delayMs);
        }

        @Override
        public void cancel(Runnable task) {
            mainHandler.removeCallbacks(task);
        }

        @Override
        public long nowMs() {
            return android.os.SystemClock.elapsedRealtime();
        }
    };
    private final ReconnectScheduler ytReconnect = new ReconnectScheduler(retryTimer);
    /** Riêng cho việc tìm danh sách bài, để đang tìm bài khác thì bài đang chờ mạng vẫn tự phát tiếp. */
    private final ReconnectScheduler searchReconnect = new ReconnectScheduler(retryTimer);
    /** Số của lần tìm danh sách bài gần nhất. */
    private int searchSeq = 0;
    /** Từ khóa đang tìm hoặc đang chờ mạng để tìm lại; rỗng là không tìm gì. */
    private String runningQuery = "";
    /** Yêu cầu phát nhạc đang chờ YouTube trả lời; bằng requestSeq nghĩa là đang chờ. */
    private int askingSeq = -1;
    /** Lúc bắt đầu xin luồng nhạc của một bài; 0 là đang hỏi việc khác. */
    private long streamAskedAtMs = 0L;
    /** Mỗi bước hỏi YouTube đều có giới hạn riêng; đây là lưới đỡ cuối cùng để không bao giờ ngồi chờ mãi. */
    private static final long STREAM_ANSWER_TIMEOUT_MS = 90_000L;
    private final SimpleDateFormat fmtClock = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat fmtDayKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private String lastClockText = "";
    private String lastCalendarDayKey = "";
    private int clockTickCount = 0;

    private final UiStallMonitor uiStallMonitor = new UiStallMonitor();

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            Date now = new Date();
            String shortTime = fmtClock.format(now);
            if (!shortTime.equals(lastClockText)) {
                lastClockText = shortTime;
                if (txtClock != null) txtClock.setText(shortTime);
            }
            String dayKey = fmtDayKey.format(now);
            if (!dayKey.equals(lastCalendarDayKey)) {
                lastCalendarDayKey = dayKey;
                refreshCalendarIcons();
                updateTelemetryStatsUi();
            }
            if ((clockTickCount % 15) == 0 && telemetryDirty) {
                tripTracker.saveToPrefs(tripPrefs());
                telemetryDirty = false;
            }
            if ((clockTickCount++ % 5) == 0) {
                updateSignalAndRemoteStatus();
                refreshRemoteSnapshot();
            }
            if (!simulatingRoute && gpsStabilizer.isSignalStale(6500L)) {
                if (!gpsStaleUiActive) {
                    gpsStaleUiActive = true;
                    setGpsStatusUi("GPS yếu / mất tín hiệu", 1);
                    if (latestSpeedKmh != 0) {
                        latestSpeedKmh = 0;
                        updateSpeedUi(0);
                    }
                }
            }
            if (isAnyPlaying()) {
                updateNowPlayingUi();
                if (remoteServer != null && remoteServer.isPhoneWatching()) refreshRemoteSnapshot();
            }
            checkWebPlaybackStall();
            mainHandler.postDelayed(this, 1000L);
        }
    };

    private void checkWebPlaybackStall() {
        if (trackPlayRequestedMs <= 0L || !webEngineActive) return;
        long elapsed = System.currentTimeMillis() - trackPlayRequestedMs;
        if (webAudioOnlyMode && !webUserPaused) {
            if (webPositionMs > 250L) {
                trackConfirmedAdvancing = true;
                consecutiveFailedTracks = 0;
                return;
            }
            if (!trackConfirmedAdvancing && elapsed >= 6500L && elapsed < 22000L) {
                evalWebJs("var v=document.querySelector('video');if(v&&v.paused){v.play().catch(function(){});}");
            } else if (!trackConfirmedAdvancing && elapsed >= 22000L) {
                trackPlayRequestedMs = 0L;
                if (currentResults.size() > 1) {
                    playNextTrackOrRandomRelated(false, requestSeq);
                } else {
                    setErrorState("Nhạc không chạy (bị chặn tự phát hoặc mạng yếu)");
                }
            }
        }
    }

    /** Chạy suốt, cả khi app nằm nền: lúc đang xem bản đồ của app khác mà nhạc đứng thì vẫn phải tự nối lại. */
    private final Runnable playbackGuardTick = new Runnable() {
        @Override
        public void run() {
            mainHandler.postDelayed(this, 1000L);
            watchPlayback();
        }
    };

    private void watchPlayback() {
        if (isAskingYouTube() && streamAskedAtMs > 0L
                && android.os.SystemClock.elapsedRealtime() - streamAskedAtMs >= STREAM_ANSWER_TIMEOUT_MS) {
            askingSeq = -1;
            lastAudioErrorDetail = "Lỗi mạng www.youtube.com: timeout";
            onTrackAudioUnavailable(requestSeq, lastAudioErrorDetail);
            return;
        }
        if (player == null || webEngineActive || isLoadingAnotherTrack()) return;
        int state = player.getPlaybackState();
        PlaybackGuard.State seen = !player.getPlayWhenReady() ? PlaybackGuard.State.SILENT_ON_PURPOSE
                : state == Player.STATE_BUFFERING ? PlaybackGuard.State.WAITING_FOR_DATA
                : state == Player.STATE_READY ? PlaybackGuard.State.PLAYING
                : PlaybackGuard.State.SILENT_ON_PURPOSE;
        PlaybackGuard.Verdict verdict = playbackGuard.look(
                android.os.SystemClock.elapsedRealtime(), seen, player.getCurrentPosition(), isPlayingLive());
        if (playbackGuard.isSettled()) {
            streamSwitches = 0;
            playerRebuiltForTrack = false;
        }
        if (verdict == PlaybackGuard.Verdict.FINE) return;
        if (playingLocalPlaylist) {
            NetTrace.add("Tệp trên xe không chạy: " + currentTrackTitle);
            if (localMediaItems.size() > 1) playNextTrackOrRandomRelated(false, requestSeq);
            else setErrorState("Tệp này không phát được");
        } else if (verdict == PlaybackGuard.Verdict.STARVED) {
            lastAudioErrorDetail = "Lỗi mạng googlevideo.com: timeout";
            if (ytResolver != null) ytResolver.invalidateCachedStream(activeWebVideoId);
            onTrackAudioUnavailable(requestSeq, lastAudioErrorDetail);
        } else {
            lastAudioErrorDetail = "Trình phát đứng im";
            if (!rebuildPlayerAndContinue()) onTrackAudioUnavailable(requestSeq, lastAudioErrorDetail);
        }
    }

    /**
     * Đã chọn bài mới nhưng link chưa về, bài cũ vẫn đang phát nốt. Lúc này bài cũ hết hay hỏng đều không còn quan trọng;
     * nếu vẫn xử lý thì app nhảy sang một bài khác, đè mất bài người lái vừa chọn.
     */
    private boolean isLoadingAnotherTrack() {
        if (playingLocalPlaylist) return false;
        String wanted = YouTubeResolver.extractVideoId(activeWebVideoId);
        return !playerVideoId.equals(wanted != null ? wanted : "");
    }

    /** Sau khi mở app một lúc (để không làm chậm khởi động) thì hỏi xem có bản mới. */
    private static final long UPDATE_CHECK_DELAY_MS = 60_000L;
    private static final int UPDATE_RETRIES = 5;
    private final Runnable updateCheck = () -> checkForUpdate(false);
    private int updateRetries = 0;
    private AlertDialog updateDialog;

    private void checkForUpdate(final boolean asked) {
        if (AppUpdater.REPO.length() == 0) {
            if (asked) Toast.makeText(this, "Tự cập nhật: " + AppUpdater.status, Toast.LENGTH_LONG).show();
            return;
        }
        if (asked) Toast.makeText(this, "Đang kiểm tra bản mới...", Toast.LENGTH_SHORT).show();
        final Context app = getApplicationContext();
        CarThreads.start("cap-nhat", CarThreads.WAITED_FOR, () -> {
            final java.io.File apk = AppUpdater.checkAndDownload(app, TlsHelper.createOkHttpClient(app));
            mainHandler.post(() -> {
                if (isFinishing()) return;
                if (apk != null) offerUpdate(apk, asked);
                else if (asked) Toast.makeText(this, "Tự cập nhật: " + AppUpdater.status, Toast.LENGTH_LONG).show();
                else if (AppUpdater.worthRetrying && ++updateRetries <= UPDATE_RETRIES) {
                    mainHandler.postDelayed(updateCheck, 3 * 60_000L); // điện thoại chưa phát mạng lúc nổ máy
                }
            });
        });
    }

    /** Chỉ mời cài khi xe đang dừng và đang ở màn hình app, để không che đường đi lúc đang lái. */
    private void offerUpdate(final java.io.File apk, final boolean asked) {
        if (isFinishing() || (updateDialog != null && updateDialog.isShowing())) return;
        if (!asked && (!launcherVisible || latestSpeedKmh >= 5)) {
            mainHandler.postDelayed(() -> offerUpdate(apk, false), 30_000L);
            return;
        }
        if (AppUpdater.isRooted() && !isMusicWanted()) {
            Toast.makeText(this, "Đang cài bản mới, app sẽ đóng trong giây lát", Toast.LENGTH_LONG).show();
            CarThreads.start("cai-ban-moi", CarThreads.WAITED_FOR, () -> {
                if (!AppUpdater.installSilently(apk)) mainHandler.post(() -> askToInstall(apk));
            });
            return;
        }
        askToInstall(apk);
    }

    private void askToInstall(final java.io.File apk) {
        if (isFinishing()) return;
        updateDialog = new AlertDialog.Builder(this)
                .setTitle("Có bản mới")
                .setMessage("Đã tải xong. Cài bây giờ? Nhạc sẽ tạm ngắt trong lúc cài.")
                .setPositiveButton("Cài đặt", (d, w) -> {
                    try {
                        AppUpdater.openInstaller(this, apk);
                    } catch (Exception e) {
                        Toast.makeText(this, "Không mở được trình cài đặt. Tệp nằm ở " + apk.getPath(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Để sau", null)
                .create();
        updateDialog.show();
    }

    private void startAsking(int seq, boolean forStream) {
        askingSeq = seq;
        streamAskedAtMs = forStream ? android.os.SystemClock.elapsedRealtime() : 0L;
    }

    /** @return false nếu trong lúc chờ đã chuyển sang việc khác, câu trả lời này phải bỏ đi */
    private boolean gotAnswer(int seq) {
        if (seq != requestSeq) return false;
        askingSeq = -1;
        mainHandler.post(this::updateNowPlayingUi); // hết chờ thì nút phát/dừng phải đúng lại, kể cả khi lỗi
        return true;
    }

    private boolean isAskingYouTube() {
        return askingSeq == requestSeq;
    }

    /** Nhạc đang chạy hoặc sẽ tự chạy khi mạng cho phép; false là im tiếng vì đã tạm dừng hay chưa chọn bài. */
    private boolean isMusicWanted() {
        return isAnyPlaying() || isAskingYouTube() || ytReconnect.isWaiting()
                || (player != null && player.getPlayWhenReady() && player.getPlaybackState() == Player.STATE_BUFFERING);
    }

    private boolean isPlayingLive() {
        return !playingLocalPlaylist && currentStreamResult != null && currentStreamResult.isLive;
    }

    private void setGpsStatusUi(String text, int dotState) {
        if (txtGpsStatus != null && !text.equals(lastGpsUiText)) {
            lastGpsUiText = text;
            txtGpsStatus.setText(text);
        }
        if (dotGps != null && dotState != lastGpsDotState) {
            lastGpsDotState = dotState;
            dotGps.setBackgroundResource(dotState == 2 ? R.drawable.bg_dot_green
                    : (dotState == 1 ? R.drawable.bg_dot_amber : R.drawable.bg_dot_red));
        }
    }

    private final LocationListener gpsListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            if (location != null && "gps".equals(location.getProvider())) {
                TlsHelper.noteGpsTimeMs(location.getTime());
            }
            double prevLat = lastCarLat;
            double prevLon = lastCarLon;
            float prevBearing = lastCarBearing;
            if (!gpsStabilizer.acceptLiveFix(location)) return;
            gpsStaleUiActive = false;
            lastCarLat = gpsStabilizer.lat;
            lastCarLon = gpsStabilizer.lon;
            lastCarBearing = gpsStabilizer.bearingDeg;
            if (gpsStabilizer.speedKmh >= 2 || (location.hasBearing() && location.getBearing() != 0f)) {
                hasCarBearing = true;
            }
            if (prevLat != 0.0 && prevLon != 0.0
                    && RouteResolver.distanceMeters(prevLat, prevLon, lastCarLat, lastCarLon) > 500.0) {
                speedLimitStabilityFilter.reset();
                resetTrafficVoiceAlertState();
            }
            hasLastGpsFix = true;
            int speedKmh = gpsStabilizer.speedKmh;
            latestSpeedKmh = speedKmh;
            if (!simulatingRoute) {
                updateSpeedUi(speedKmh);
                if (gpsTrackHistoryEnabled) {
                    tripTracker.onGpsSample(lastCarLat, lastCarLon, speedKmh,
                            System.currentTimeMillis(), fmtDayKey.format(new Date()));
                    telemetryDirty = true;
                }
                updateTelemetryStatsUi();
            }
            String gpsText = (gpsStabilizer.accuracyMeters > 0f && gpsStabilizer.accuracyMeters < 150f)
                    ? ("GPS ổn định (±" + Math.round(gpsStabilizer.accuracyMeters) + "m)")
                    : "GPS đã khóa vệ tinh";
            setGpsStatusUi(gpsText, 2);
            boolean movedSignificantly = RouteResolver.distanceMeters(prevLat, prevLon, lastCarLat, lastCarLon) >= 1.5
                    || Math.abs(lastCarBearing - prevBearing) >= 2f;
            if (movedSignificantly || activeRoute != null) {
                updateRouteProgressFromCarPosition();
            }
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
            setGpsStatusUi("Đang dò tín hiệu GPS...", 1);
        }

        @Override
        public void onProviderDisabled(String provider) {
            setGpsStatusUi("GPS đang tắt", 0);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        launcherRunning = true;
        activeInstance = this;
        super.onCreate(savedInstanceState);
        PerfProbe.markStartup("bắt đầu dựng màn hình");
        PerfProbe.startupStep("");
        SharedPreferences savedPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        StartupSampler.startIfAsked(savedPrefs);
        CarPlayRouteView.setPlainDrawing(savedPrefs.getBoolean(DiagnosticsDialog.PREF_PLAIN_MAP, false));
        PerfProbe.startupStep("cài đặt");

        SystemKeyboardGuard.block(getWindow());
        setContentView(R.layout.activity_main);
        PerfProbe.startupStep("bố cục");
        enableImmersiveMode();

        bindViews();
        PerfProbe.startupStep("gắn");
        setupSystemServices();
        PerfProbe.startupStep("dịch vụ");
        setupCarPlayChrome();
        PerfProbe.startupStep("khung");

        ytLibrary = new YouTubeLibraryStore(getSharedPreferences(PREFS_NAME, MODE_PRIVATE));
        thumbDiskCache = new ThumbDiskCache(getCacheDir());
        PerfProbe.startupStep("thư viện");
        setupSearchUi();
        PerfProbe.startupStep("tìm kiếm");
        setupDockButtons();
        PerfProbe.startupStep("dock");
        setupPresetButtons();
        PerfProbe.startupStep("nút nhanh");
        setupTransportControls();
        PerfProbe.startupStep("trình phát");
        setupRemoteSheet();
        PerfProbe.startupStep("bảng iPhone");
        applyCockpitTheme();
        PerfProbe.startupStep("giao diện màu");

        // Chờ vẽ xong khung hình đầu tiên rồi mới nạp phần còn lại để tránh treo logo đầu xe. Android 4.x chạy lệnh
        // post() lúc này ngay TRƯỚC lần vẽ đầu tiên, nên phải post thêm một lần nữa thì màn hình mới hiện ra trước.
        final View decor = getWindow() != null ? getWindow().getDecorView() : null;
        if (decor != null) {
            decor.post(() -> decor.post(this::completeDeferredBootStartup));
        } else {
            mainHandler.post(this::completeDeferredBootStartup);
        }
    }

    /**
     * Phần còn lại của việc khởi động, chạy ngay sau khi khung hình đầu tiên hiện ra. Trên luồng giao diện chỉ
     * gắn nút và tạo đối tượng nhẹ; mọi việc nặng nằm trong startBackgroundStartup().
     */
    private void completeDeferredBootStartup() {
        if (isFinishing()) return;
        PerfProbe.startupStep("vẽ lần đầu");
        PerfProbe.markStartup("màn hình hiện ra");
        final Context appCtx = getApplicationContext();
        offlineMapStore = new OfflineMapStore(appCtx, null);
        offlinePlaceIndex = new OfflinePlaceIndex(appCtx);
        trafficAlertStore = new TrafficAlertStore(appCtx);
        CarPlayRouteView.setTrafficAlertStore(trafficAlertStore);
        carHotspotHelper = new CarHotspotHelper(this);
        activeRemoteMode = Math.max(0, Math.min(1,
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(KEY_REMOTE_MODE, 0)));

        // Mỗi thẻ bài hát có 30 thành phần: để sang khung hình thứ hai thì dock, bản đồ và ô tìm kiếm hiện ra trước.
        if (gridYtHomeFeed != null) {
            gridYtHomeFeed.setAdapter(welcomeFeedAdapter);
            gridYtHomeFeed.post(this::updateYouTubeGridColumns);
        }
        setupPlayer();
        PerfProbe.startupStep("nhạc");
        setupRouteControls();
        PerfProbe.startupStep("bản đồ");
        setupSpeedBubble();
        setupCarPlayGrid();
        PerfProbe.startupStep("lưới app");
        registerUsbStorageMonitor();
        startBackgroundStartup(appCtx);
        PerfProbe.startupStep("còn lại");
        PerfProbe.startupStepsDone();
    }

    /**
     * Khởi động nền theo thứ tự người lái cần: (1) mạng và YouTube để bấm là nghe được, (2) bản đồ offline,
     * (3) các việc quét, lập chỉ mục chạy sau cùng khi máy đã rảnh.
     */
    private void startBackgroundStartup(final Context appCtx) {
        final OfflineMapStore mapStore = offlineMapStore;
        final OfflinePlaceIndex placeIndex = offlinePlaceIndex;
        startupAttempts++;
        Thread startupIoThread = new Thread(() -> {
            try {
                final OkHttpClient sharedClient = TlsHelper.createOkHttpClient(appCtx);
                if (!TlsHelper.isReady() && startupAttempts < MAX_STARTUP_ATTEMPTS) {
                    throw new IllegalStateException("TLS chưa sẵn sàng");
                }
                final YouTubeResolver newYtResolver =
                        new YouTubeResolver(appCtx, TlsHelper.createYouTubeClient(appCtx));
                mainHandler.post(() -> onYouTubeReady(sharedClient, newYtResolver));
                newYtResolver.prewarmAsync();

                final OfflineVectorTileProvider vectorProvider = new OfflineVectorTileProvider(appCtx);
                final OfflineRouterEngine routerEngine = new OfflineRouterEngine(appCtx, mapStore);
                routerEngine.setVectorTileProvider(vectorProvider);
                final RouteResolver newRouteResolver = new RouteResolver(appCtx, sharedClient);
                newRouteResolver.setOfflineEngines(placeIndex, routerEngine, vectorProvider);
                final VoiceNavigator newVoiceNavigator = new VoiceNavigator(
                        appCtx, sharedClient, voiceProfile, speaking ->
                        mainHandler.post(() -> {
                            if (bluetoothAudioMixHelper != null) {
                                bluetoothAudioMixHelper.setVoiceNavDucking(speaking);
                            } else {
                                setActiveMediaVolume(speaking ? 0.16f : 1.0f);
                            }
                        }));
                mainHandler.post(() -> onNavigationReady(
                        appCtx, vectorProvider, routerEngine, newRouteResolver, newVoiceNavigator));

                mapStore.resolveOrInitRootDir();
                final boolean mapReady = vectorProvider.reloadFromStore(mapStore);
                mainHandler.post(() -> onStartupFinished(mapReady));
            } catch (Throwable e) {
                android.util.Log.e("MainActivity", "startup", e);
                mainHandler.post(() -> {
                    if (ytResolver == null && startupAttempts < MAX_STARTUP_ATTEMPTS) {
                        // Vừa nổ máy, nhiều app cùng chạy nên có thể thiếu RAM: chờ máy rảnh rồi khởi động lại phần này.
                        mainHandler.postDelayed(() -> {
                            if (!isGone()) startBackgroundStartup(appCtx);
                        }, 4_000L);
                    } else {
                        onStartupFinished(false);
                    }
                });
            }
        }, "car-startup-io");
        startupIoThread.setDaemon(true);
        startupIoThread.start();
    }

    private static final int MAX_STARTUP_ATTEMPTS = 3;
    private volatile int startupAttempts = 0;

    static long coverBytesInRam() {
        MainActivity shown = activeInstance;
        return shown != null ? shown.ytThumbCache.size() : 0L;
    }

    /** Màn hình này đã đóng (hoặc đã được tạo lại): các việc nền hoàn tất muộn không được đụng vào nữa. */
    private boolean isGone() {
        return isFinishing() || activeInstance != this;
    }

    private void onYouTubeReady(OkHttpClient sharedClient, YouTubeResolver newYtResolver) {
        if (isGone()) {
            newYtResolver.shutdown();
            return;
        }
        sharedHttpClient = sharedClient;
        // Cùng client với chỗ lấy link, nên trình phát dùng lại luôn kết nối vừa mở lúc thử link.
        OkHttpClient streamClient = TlsHelper.createYouTubeClient(getApplicationContext()).newBuilder()
                .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
                .build();
        httpDataSourceFactory = new OkHttp3DataSource.Factory(streamClient, "Mozilla/5.0 (Linux; Android 4.4.4)");
        playbackDataSourceFactory = new DefaultDataSource.Factory(this, httpDataSourceFactory);
        ytResolver = newYtResolver;
        PerfProbe.markStartup("YouTube sẵn sàng");
        mainHandler.removeCallbacks(updateCheck);
        mainHandler.postDelayed(updateCheck, UPDATE_CHECK_DELAY_MS);
        CarPlayRouteView.setTileClient(sharedClient);
        final Runnable waiting = youTubeReadyAction;
        youTubeReadyAction = null;
        if (waiting != null) {
            txtVideoStatus.setText("Đang kết nối YouTube...");
            waiting.run();
        }
        if (activeYtNavTab == YT_NAV_HOME) {
            renderWelcomePlayedFeed(); // có mạng rồi: nạp ảnh bìa cho danh sách lưu từ lần trước
        }
        // Đã có danh sách cũ để xem thì đợi vài giây mới làm mới, nhường mạng và CPU cho bài người lái vừa bấm.
        mainHandler.postDelayed(() -> {
            if (!isFinishing()) loadYouTubeHomeFeed(false);
        }, waiting == null && ytHomeLoadedItems.isEmpty() ? 0L : 5_000L);
        NetHealthChecker.probeAsync(getApplicationContext(), () -> mainHandler.post(() -> {
            if (!isFinishing() && bigRouteView != null) bigRouteView.invalidate();
        }));
    }

    private void onNavigationReady(
            Context appCtx,
            OfflineVectorTileProvider vectorProvider,
            OfflineRouterEngine routerEngine,
            RouteResolver newRouteResolver,
            VoiceNavigator newVoiceNavigator) {
        if (isGone()) {
            newVoiceNavigator.shutdown();
            return;
        }
        offlineVectorTileProvider = vectorProvider;
        offlineRouterEngine = routerEngine;
        routeResolver = newRouteResolver;
        voiceNavigator = newVoiceNavigator;
        newVoiceNavigator.setVoiceProfile(voiceProfile);
        CarPlayRouteView.configureOfflineTileSources(appCtx, offlineMapStore, vectorProvider);
        if (isRouteExpanded && hasLastGpsFix && activeSpeedLimitKmh <= 0) {
            maybeRefreshRoadAndSpeedLimitAsync(lastCarLat, lastCarLon, true);
        }
        if (bigRouteView != null) bigRouteView.invalidate();
        startRemoteServer();
    }

    private void onStartupFinished(boolean mapReady) {
        if (isGone()) return;
        startupFinished = true;
        PerfProbe.markStartup(mapReady ? "bản đồ trong máy sẵn sàng" : "xong, không có bản đồ trong máy");
        if (youTubeReadyAction != null) { // vẫn còn việc chờ nghĩa là các lần khởi động YouTube đều hỏng
            youTubeReadyAction = null;
            setErrorState("Chưa khởi động được YouTube. Chọn lại bài để thử lần nữa");
        }
        if (mapReady && bigRouteView != null) bigRouteView.invalidate();
        updateMapChromeButtons();
        mainHandler.postDelayed(this::runIdleStartupTasks, 3_000L);
    }

    /** Các việc quét và nạp sẵn: không ai chờ kết quả ngay nên để sau khi màn hình đã dùng được. */
    private void runIdleStartupTasks() {
        if (isGone()) return;
        startLoadingGridApps();
        refreshUsbStorageAndMediaAsync(false);
        mainHandler.postDelayed(usbBootRetryTask, 9_000L); // lúc mới nổ máy, USB có thể nhận muộn
        thumbExecutor.execute(() -> thumbDiskCache.prune());
        if (trafficAlertStore == null) return;
        trafficAlertStore.preloadBundledVietnamDataAsync(() -> mainHandler.post(() -> {
            if (isFinishing()) return;
            double refreshLat = simulatingRoute ? simLat : lastCarLat;
            double refreshLon = simulatingRoute ? simLon : lastCarLon;
            if ((refreshLat == 0.0 && refreshLon == 0.0)
                    || Double.isNaN(refreshLat)
                    || Double.isNaN(refreshLon)) {
                seedLastKnownLocation();
                refreshLat = lastCarLat;
                refreshLon = lastCarLon;
            }
            maybeRefreshRoadAndSpeedLimitAsync(refreshLat, refreshLon, true);
            if (bigRouteView != null && isRouteExpanded) {
                bigRouteView.invalidate();
            }
        }));
    }

    private void setupSystemServices() {
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        wifiManager = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        bluetoothAudioMixHelper = new BluetoothAudioMixHelper(
                this,
                audioManager,
                (volume, ducking) -> setActiveMediaVolume(volume)
        );
        bluetoothAudioMixHelper.start();
    }

    private void bindViews() {
        wallpaperView = findViewById(R.id.wallpaperView);
        signalStatusView = findViewById(R.id.signalStatusView);

        txtClock = findViewById(R.id.txtClock);
        carSpeedGauge = findViewById(R.id.carSpeedGauge);
        colTripLeft = findViewById(R.id.colTripLeft);
        colTripRight = findViewById(R.id.colTripRight);
        txtTripDist = findViewById(R.id.txtTripDist);
        txtTodayDist = findViewById(R.id.txtTodayDist);
        txtDriveTime = findViewById(R.id.txtDriveTime);
        txtAvgSpeed = findViewById(R.id.txtAvgSpeed);
        applyIosTypography(txtClock, -0.02f, true);
        applyIosTypography(txtTripDist, -0.02f, true);
        applyIosTypography(txtTodayDist, -0.02f, true);
        applyIosTypography(txtDriveTime, -0.02f, true);
        applyIosTypography(txtAvgSpeed, -0.02f, true);
        txtGpsStatus = findViewById(R.id.txtGpsStatus);
        txtRemoteHint = findViewById(R.id.txtRemoteHint);
        txtVideoStatus = findViewById(R.id.txtVideoStatus);
        applyIosTypography(txtVideoStatus, -0.02f, false);
        txtResultsHeader = findViewById(R.id.txtResultsHeader);
        txtNowPlayingTitle = findViewById(R.id.txtNowPlayingTitle);
        txtNowPlayingSub = findViewById(R.id.txtNowPlayingSub);
        txtTimeCur = findViewById(R.id.txtTimeCur);
        txtTimeDur = findViewById(R.id.txtTimeDur);
        applyIosTypography(txtNowPlayingTitle, -0.02f, false);
        applyIosTypography(txtTimeCur, 0f, true);
        applyIosTypography(txtTimeDur, 0f, true);
        txtSheetUrls = findViewById(R.id.txtSheetUrls);
        txtSheetNetworkStatus = findViewById(R.id.txtSheetNetworkStatus);
        txtSheetPortHint = findViewById(R.id.txtSheetPortHint);
        txtSheetQrEmpty = findViewById(R.id.txtSheetQrEmpty);
        txtSheetQrCaption = findViewById(R.id.txtSheetQrCaption);
        txtSheetGuide = findViewById(R.id.txtSheetGuide);
        dotSheetRemote = findViewById(R.id.dotSheetRemote);
        imgSheetQr = findViewById(R.id.imgSheetQr);
        btnSheetSwitchIp = findViewById(R.id.btnSheetSwitchIp);
        btnSheetRefreshIp = findViewById(R.id.btnSheetRefreshIp);
        btnSheetModeWifi = findViewById(R.id.btnSheetModeWifi);
        btnSheetModeHotspot = findViewById(R.id.btnSheetModeHotspot);
        btnSheetModeAction = findViewById(R.id.btnSheetModeAction);
        btnSheetEditHotspot = findViewById(R.id.btnSheetEditHotspot);
        btnSheetMirrorApp = findViewById(R.id.btnSheetMirrorApp);

        edtVideoId = findViewById(R.id.edtVideoId);
        progressVideo = findViewById(R.id.progressVideo);
        progressNowPlaying = findViewById(R.id.progressNowPlaying);
        dotGps = findViewById(R.id.dotGps);
        dotVideo = findViewById(R.id.dotVideo);
        dockPanel = findViewById(R.id.dockPanel);
        dockResizeHandle = findViewById(R.id.dockResizeHandle);
        dockItemsContainer = findViewById(R.id.dockItemsContainer);
        cardMedia = findViewById(R.id.cardMedia);
        cardMap = findViewById(R.id.cardMap);
        if (cardMap != null) {
            cardMap.setCornerRadiusDp(16f);
        }
        layoutMediaTopBar = findViewById(R.id.layoutMediaTopBar);
        btnMediaPaneDragGrip = findViewById(R.id.btnMediaPaneDragGrip);
        btnMapPaneDragGrip = findViewById(R.id.btnMapPaneDragGrip);
        imgMediaPaneGrip = findViewById(R.id.imgMediaPaneGrip);
        imgMediaPaneSwap = findViewById(R.id.imgMediaPaneSwap);
        imgMapPaneGrip = findViewById(R.id.imgMapPaneGrip);
        imgMapPaneSwap = findViewById(R.id.imgMapPaneSwap);
        txtDualSplitBadge = findViewById(R.id.txtDualSplitBadge);
        layoutDualDropOverlay = findViewById(R.id.layoutDualDropOverlay);
        txtDropZoneLeft = findViewById(R.id.txtDropZoneLeft);
        txtDropZoneRight = findViewById(R.id.txtDropZoneRight);
        rightWidgetsColumn = findViewById(R.id.rightWidgetsColumn);
        telemetryCard = findViewById(R.id.telemetryCard);
        cardNowPlaying = findViewById(R.id.cardNowPlaying);
        spacerCards = findViewById(R.id.spacerCards);
        spacerRightCards = findViewById(R.id.spacerRightCards);
        searchBar = findViewById(R.id.searchBar);
        layoutDashboard = findViewById(R.id.layoutDashboard);
        layoutAppGrid = findViewById(R.id.layoutAppGrid);
        layoutWallpaperPicker = findViewById(R.id.layoutWallpaperPicker);
        layoutIdleWelcome = findViewById(R.id.layoutIdleWelcome);
        layoutAudioStage = findViewById(R.id.layoutAudioStage);
        txtWelcomeFeedHeader = findViewById(R.id.txtWelcomeFeedHeader);
        gridYtHomeFeed = findViewById(R.id.gridYtHomeFeed);
        btnMediaBack = findViewById(R.id.btnMediaBack);
        imgTopYtLogo = findViewById(R.id.imgTopYtLogo);
        btnYtTopHome = findViewById(R.id.btnYtTopHome);
        imgNavYtLogo = findViewById(R.id.imgNavYtLogo);
        btnYtNavHome = findViewById(R.id.btnYtNavHome);
        btnYtNavHistory = findViewById(R.id.btnYtNavHistory);
        btnYtNavPlaylists = findViewById(R.id.btnYtNavPlaylists);
        btnYtNavFavorites = findViewById(R.id.btnYtNavFavorites);
        btnYtNavChannels = findViewById(R.id.btnYtNavChannels);
        btnYtNavLocal = findViewById(R.id.btnYtNavLocal);
        txtYtNavYouHeader = findViewById(R.id.txtYtNavYouHeader);
        imgYtNavHome = findViewById(R.id.imgYtNavHome);
        imgYtNavHistory = findViewById(R.id.imgYtNavHistory);
        imgYtNavPlaylist = findViewById(R.id.imgYtNavPlaylist);
        imgYtNavFavorite = findViewById(R.id.imgYtNavFavorite);
        imgYtNavChannel = findViewById(R.id.imgYtNavChannel);
        imgYtNavLocal = findViewById(R.id.imgYtNavLocal);
        txtYtNavHome = findViewById(R.id.txtYtNavHome);
        txtYtNavHistory = findViewById(R.id.txtYtNavHistory);
        txtYtNavPlaylists = findViewById(R.id.txtYtNavPlaylists);
        txtYtNavFavorites = findViewById(R.id.txtYtNavFavorites);
        txtYtNavChannels = findViewById(R.id.txtYtNavChannels);
        txtYtNavLocal = findViewById(R.id.txtYtNavLocal);
        btnYtActionPrimary = findViewById(R.id.btnYtActionPrimary);
        btnYtActionSecondary = findViewById(R.id.btnYtActionSecondary);
        cardYtUpNext = findViewById(R.id.cardYtUpNext);
        txtUpNextEyebrow = findViewById(R.id.txtUpNextEyebrow);
        txtUpNextTitle = findViewById(R.id.txtUpNextTitle);
        txtUpNextSub = findViewById(R.id.txtUpNextSub);
        btnUpNextPlay = findViewById(R.id.btnUpNextPlay);
        applyIosTypography(txtWelcomeFeedHeader, -0.02f, false);
        applyIosTypography(txtUpNextTitle, -0.015f, false);
        txtAudioStageTitle = findViewById(R.id.txtAudioStageTitle);
        txtAudioStageSub = findViewById(R.id.txtAudioStageSub);
        vinylAudioStage = findViewById(R.id.vinylAudioStage);
        txtStageTimeCur = findViewById(R.id.txtStageTimeCur);
        txtStageTimeDur = findViewById(R.id.txtStageTimeDur);
        applyIosTypography(txtAudioStageTitle, -0.02f, false);
        applyIosTypography(txtStageTimeCur, 0f, true);
        applyIosTypography(txtStageTimeDur, 0f, true);
        progressAudioStage = findViewById(R.id.progressAudioStage);
        btnStagePrev = findViewById(R.id.btnStagePrev);
        btnStageRew = findViewById(R.id.btnStageRew);
        btnStagePlayPause = findViewById(R.id.btnStagePlayPause);
        btnStageFwd = findViewById(R.id.btnStageFwd);
        btnStageNext = findViewById(R.id.btnStageNext);
        btnAudioRandomToggle = findViewById(R.id.btnAudioRandomToggle);
        btnAudioOpenList = findViewById(R.id.btnAudioOpenList);
        btnAudioHistory = findViewById(R.id.btnAudioHistory);
        btnAudioFavorite = findViewById(R.id.btnAudioFavorite);
        btnAudioDownloadUsb = findViewById(R.id.btnAudioDownloadUsb);
        btnAudioChannel = findViewById(R.id.btnAudioChannel);
        btnAudioTryVideo = findViewById(R.id.btnAudioTryVideo);
        scrollWelcomeSearchHistory = findViewById(R.id.scrollWelcomeSearchHistory);
        layoutWelcomeSearchChips = findViewById(R.id.layoutWelcomeSearchChips);
        btnTabResults = findViewById(R.id.btnTabResults);
        btnTabPlayed = findViewById(R.id.btnTabPlayed);
        btnTabSearches = findViewById(R.id.btnTabSearches);
        btnTabLocal = findViewById(R.id.btnTabLocal);
        btnClearHistory = findViewById(R.id.btnClearHistory);
        btnBackToAudioStage = findViewById(R.id.btnBackToAudioStage);
        layoutSearchResults = findViewById(R.id.layoutSearchResults);
        layoutRemoteSheet = findViewById(R.id.layoutRemoteSheet);

        btnDashOpenMap = findViewById(R.id.btnDashOpenMap);
        btnCarPlayHome = findViewById(R.id.btnCarPlayHome);
        btnToggleRightPanel = findViewById(R.id.btnToggleRightPanel);
        btnRightPanelHide = findViewById(R.id.btnRightPanelHide);
        btnRightPlayerHide = findViewById(R.id.btnRightPlayerHide);
        btnMapToggleRight = findViewById(R.id.btnMapToggleRight);
        btnMapFullscreen = findViewById(R.id.btnMapFullscreen);
        btnDashPrev = findViewById(R.id.btnDashPrev);
        btnDashRew = findViewById(R.id.btnDashRew);
        btnDashPlayPause = findViewById(R.id.btnDashPlayPause);
        waveNowPlaying = findViewById(R.id.waveNowPlaying);
        layoutRightSoloArt = findViewById(R.id.layoutRightSoloArt);
        vinylRightSolo = findViewById(R.id.vinylRightSolo);
        spacerNpMid = findViewById(R.id.spacerNpMid);
        spacerNpBottom = findViewById(R.id.spacerNpBottom);
        btnDashFwd = findViewById(R.id.btnDashFwd);
        btnDashNext = findViewById(R.id.btnDashNext);

        gridSearchResults = findViewById(R.id.gridSearchResults);
        carPlayGridStage = findViewById(R.id.carPlayGridStage);
        webFullscreenContainer = findViewById(R.id.webFullscreenContainer);
        layoutPageDots = findViewById(R.id.layoutPageDots);
        youtubeWebView = null;
        txtSeekBadge = findViewById(R.id.txtSeekBadge);
        btnQuality = findViewById(R.id.btnQuality);
        btnPlayerMode = findViewById(R.id.btnPlayerMode);
        btnShowResults = findViewById(R.id.btnShowResults);
        btnYtDownloadUsb = findViewById(R.id.btnYtDownloadUsb);
        btnPagePrev = findViewById(R.id.btnPagePrev);
        btnPageNext = findViewById(R.id.btnPageNext);
        btnGridReorder = findViewById(R.id.btnGridReorder);
        btnGridResetOrder = findViewById(R.id.btnGridResetOrder);
        txtGridReorderBanner = findViewById(R.id.txtGridReorderBanner);

        layoutHudNavCenter = findViewById(R.id.layoutHudNavCenter);
        layoutRouteExpanded = findViewById(R.id.layoutRouteExpanded);
        layoutMapSearchPill = findViewById(R.id.layoutMapSearchPill);
        imgMapSearchPin = findViewById(R.id.imgMapSearchPin);
        layoutMapTurnCard = findViewById(R.id.layoutMapTurnCard);
        layoutMapLeftHudStack = findViewById(R.id.layoutMapLeftHudStack);
        layoutMapTopBanner = findViewById(R.id.layoutMapTopBanner);
        layoutMapThenPill = findViewById(R.id.layoutMapThenPill);
        txtMapThenText = findViewById(R.id.txtMapThenText);
        mapSpeedSignGauge = findViewById(R.id.mapSpeedSignGauge);
        layoutMapZoomCapsule = findViewById(R.id.layoutMapZoomCapsule);
        layoutMapBottomCard = findViewById(R.id.layoutMapBottomCard);
        layoutMapTypePopover = findViewById(R.id.layoutMapTypePopover);
        layoutMapStepsSheet = findViewById(R.id.layoutMapStepsSheet);
        listMapStepsSheet = findViewById(R.id.listMapStepsSheet);
        btnMapStepsToggle = findViewById(R.id.btnMapStepsToggle);
        btnMapLayerPopover = findViewById(R.id.btnMapLayerPopover);
        btnPopMapStandard = findViewById(R.id.btnPopMapStandard);
        btnPopMapDark = findViewById(R.id.btnPopMapDark);
        btnPopMapSatellite = findViewById(R.id.btnPopMapSatellite);
        btnPopMapTraffic = findViewById(R.id.btnPopMapTraffic);
        btnPopMapDayDeep = findViewById(R.id.btnPopMapDayDeep);
        btnPopMapDaySoft = findViewById(R.id.btnPopMapDaySoft);
        btnPopMapDayBright = findViewById(R.id.btnPopMapDayBright);
        progressMapRouteBar = findViewById(R.id.progressMapRouteBar);
        layoutMapCurrentRoad = findViewById(R.id.layoutMapCurrentRoad);
        txtMapRoadName = findViewById(R.id.txtMapRoadName);
        txtMapRoadSub = findViewById(R.id.txtMapRoadSub);
        txtMapSpeedLimitBadge = findViewById(R.id.txtMapSpeedLimitBadge);
        txtMapNowTitle = findViewById(R.id.txtMapNowTitle);
        progressMapMusicBar = findViewById(R.id.progressMapMusicBar);
        txtMapMusicTime = findViewById(R.id.txtMapMusicTime);
        btnMapMusicPlayPause = findViewById(R.id.btnMapMusicPlayPause);
        btnMapMusicPrev = findViewById(R.id.btnMapMusicPrev);
        btnMapMusicNext = findViewById(R.id.btnMapMusicNext);
        imgMapMusicCover = findViewById(R.id.imgMapMusicCover);
        applyIosTypography(txtMapNowTitle, -0.02f, false);
        applyIosTypography(txtMapMusicTime, 0f, true);
        layoutMapRoutePickerPanel = findViewById(R.id.layoutMapRoutePickerPanel);
        btnPickerBack = findViewById(R.id.btnPickerBack);
        btnPickerEditDest = findViewById(R.id.btnPickerEditDest);
        txtPickerOrigin = findViewById(R.id.txtPickerOrigin);
        txtPickerDest = findViewById(R.id.txtPickerDest);
        txtPickerRouteCount = findViewById(R.id.txtPickerRouteCount);
        containerPickerRouteCards = findViewById(R.id.containerPickerRouteCards);
        txtPickerOverviewDist = findViewById(R.id.txtPickerOverviewDist);
        txtPickerOverviewTime = findViewById(R.id.txtPickerOverviewTime);
        txtPickerOverviewRoads = findViewById(R.id.txtPickerOverviewRoads);
        layoutPickerFilterChips = findViewById(R.id.layoutPickerFilterChips);
        btnPickerGoogleMaps = findViewById(R.id.btnPickerGoogleMaps);
        scrollMapBottomActions = findViewById(R.id.scrollMapBottomActions);
        btnPickerSteps = findViewById(R.id.btnPickerSteps);
        btnPickerStartNav = findViewById(R.id.btnPickerStartNav);
        bigRouteView = findViewById(R.id.bigRouteView);
        txtMiniTurn = findViewById(R.id.txtMiniTurn);
        txtMiniRouteSummary = findViewById(R.id.txtMiniRouteSummary);
        txtBigTurn = findViewById(R.id.txtBigTurn);
        txtBigTurnArrow = findViewById(R.id.txtBigTurnArrow);
        txtBigTurnDist = findViewById(R.id.txtBigTurnDist);
        txtBigRouteSummary = findViewById(R.id.txtBigRouteSummary);
        txtBigRouteNextDist = findViewById(R.id.txtBigRouteNextDist);
        btnBgAudio = findViewById(R.id.btnBgAudio);
        btnBtMix = findViewById(R.id.btnBtMix);
        btnFollowMode = findViewById(R.id.btnFollowMode);
        btnSwitchRoute = findViewById(R.id.btnSwitchRoute);
        btnMiniSwitchRoute = findViewById(R.id.btnMiniSwitchRoute);
        btnCancelRouteInMap = findViewById(R.id.btnCancelRouteInMap);
        btnMapSettings = findViewById(R.id.btnMapSettings);
        btnMapMute = findViewById(R.id.btnMapMute);
        btnMapCompass = findViewById(R.id.btnMapCompass);
        btnMapZoomIn = findViewById(R.id.btnMapZoomIn);
        btnMapZoomOut = findViewById(R.id.btnMapZoomOut);
        btnMap3D = findViewById(R.id.btnMap3D);
        btnMapTheme = findViewById(R.id.btnMapTheme);
        btnRecenterCar = findViewById(R.id.btnRecenterCar);
        btnSimulateRoute = findViewById(R.id.btnSimulateRoute);
        kbLeftSlot = findViewById(R.id.kbLeftSlot);
        kbRightSlot = findViewById(R.id.kbRightSlot);
        btnKeyboardMode = findViewById(R.id.btnKeyboardMode);
        btnPlay = findViewById(R.id.btnPlay);
        imgSearchGlyph = findViewById(R.id.imgSearchGlyph);
        layoutMapSearchResults = findViewById(R.id.layoutMapSearchResults);
        txtMapSearchHeader = findViewById(R.id.txtMapSearchHeader);
        listMapSearchResults = findViewById(R.id.listMapSearchResults);
        layoutYtSuggestResults = findViewById(R.id.layoutYtSuggestResults);
        txtYtSuggestHeader = findViewById(R.id.txtYtSuggestHeader);
        listYtSuggestResults = findViewById(R.id.listYtSuggestResults);
        speedBubbleView = findViewById(R.id.speedBubbleView);
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private void applyIosTypography(TextView tv, float letterSpacing, boolean tabular) {
        if (tv == null) return;
        try {
            tv.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        } catch (Exception ignored) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            if (letterSpacing != 0f) {
                tv.setLetterSpacing(letterSpacing);
            }
            if (tabular) {
                tv.setFontFeatureSettings("tnum");
            }
        }
    }

    private void setupCarPlayChrome() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        wallpaperDarkVariant = prefs.getBoolean(KEY_WALLPAPER_DARK, true);
        wallpaperView.setTheme(
                prefs.getInt(KEY_WALLPAPER_THEME, CarPlayWallpaperView.THEME_IOS18_AURORA),
                wallpaperDarkVariant);
        if (prefs.contains(KEY_RIGHT_TAB_TELEMETRY) || prefs.contains(KEY_RIGHT_TAB_PLAYER)) {
            showRightTelemetryTab = prefs.getBoolean(KEY_RIGHT_TAB_TELEMETRY, true);
            showRightPlayerTab = prefs.getBoolean(KEY_RIGHT_TAB_PLAYER, true);
        } else {
            boolean legacy = prefs.getBoolean(KEY_RIGHT_PANEL_VISIBLE, true);
            showRightTelemetryTab = legacy;
            showRightPlayerTab = legacy;
        }
        rightPanelVisible = showRightTelemetryTab || showRightPlayerTab;
        preferredQualityHeight = 0;
        preferredCompatTier = COMPAT_TIER_AUDIO_OR_WEB;
        preferredAudioOnly = true;
        preferWebYouTube = false;
        prefs.edit()
                .putBoolean(KEY_AUDIO_ONLY_MODE, true)
                .putBoolean(KEY_AUDIO_ONLY_MIGRATED_127, true)
                .apply();
        randomNextEnabled = prefs.getBoolean(KEY_RANDOM_NEXT, true);
        activeCompatTier = COMPAT_TIER_AUDIO_OR_WEB;
        compatAudioOnlyActive = true;
        currentActiveQualityLabel = "Audio";
        resizeModeIndex = Math.max(0, Math.min(ASPECT_MODES.length - 1, prefs.getInt(KEY_RESIZE_MODE_IDX, 0)));
        backgroundAudioEnabled = prefs.getBoolean(KEY_BG_AUDIO, true);
        btParallelAudioEnabled = prefs.getBoolean(KEY_BT_PARALLEL_AUDIO, true);
        mapDarkStyle = prefs.getBoolean(KEY_MAP_DARK, false);
        mapDisplaySettings.load(prefs, mapDarkStyle);
        mapDarkStyle = mapDisplaySettings.isDarkRendering();
        map3DEnabled = prefs.getBoolean(KEY_MAP_3D, true);
        mapHeadingUp = prefs.getBoolean(KEY_MAP_HEADING_UP, true);
        voiceNavEnabled = prefs.getBoolean(KEY_VOICE_NAV, true);
        overspeedVoiceEnabled = prefs.getBoolean(KEY_OVERSPEED_VOICE, true);
        vietmapAlertVoiceEnabled = prefs.getBoolean(KEY_VIETMAP_ALERT_VOICE, true);
        voiceProfile = VoiceNavigator.clampVoiceProfile(
                prefs.getInt(KEY_VOICE_PROFILE, VoiceNavigator.DEFAULT_VOICE_PROFILE));
        virtualNavEnabled = prefs.getBoolean(KEY_VIRTUAL_NAV_ENABLED, false);
        VirtualNavService.syncOverlay(this, virtualNavEnabled);
        showSpeedGaugeEnabled = prefs.getBoolean(KEY_SHOW_SPEED_GAUGE, true);
        showTripStatsEnabled = prefs.getBoolean(KEY_SHOW_TRIP_STATS, true);
        gpsSpeedOffsetKmh = TripTelemetryTracker.clampGpsSpeedOffset(prefs.getInt(KEY_GPS_SPEED_OFFSET, 0));
        gpsLagReductionEnabled = prefs.getBoolean(KEY_GPS_LAG_REDUCTION, true);
        gpsDenoiseEnabled = prefs.getBoolean(KEY_GPS_DENOISE, true);
        gpsTrackHistoryEnabled = prefs.getBoolean(KEY_GPS_TRACK_HISTORY, true);
        preferredGridIconDp = AppGridOrderHelper.clampGridIconDp(
                prefs.getInt(AppGridOrderHelper.KEY_GRID_ICON_DP, AppGridOrderHelper.DEFAULT_GRID_ICON_DP));
        gpsStabilizer.setFilterOptions(gpsLagReductionEnabled, gpsDenoiseEnabled);
        cockpitThemeId = CockpitThemeEngine.clampThemeId(
                prefs.getInt(CockpitThemeEngine.KEY_COCKPIT_THEME, CockpitThemeEngine.DEFAULT_THEME));
        updateBgAudioButtonUi();
        updateBtMixButtonUi();
        applyRightPanelVisibility(false);

        if (!prefs.getBoolean("dock_v160_liquid26_set", false)) {
            customDockKeys.clear();
            customDockKeys.addAll(DockCustomizer.DEFAULT_KEYS);
            dockWidthDp = DockCustomizer.DEFAULT_DOCK_WIDTH_DP;
            DockCustomizer.saveDockKeys(prefs, customDockKeys);
            prefs.edit()
                    .putInt(DockCustomizer.KEY_DOCK_WIDTH_DP, dockWidthDp)
                    .putBoolean("dock_v160_liquid26_set", true)
                    .putBoolean(DockCustomizer.KEY_DOCK_MIGRATED_LOCAL_TO_MUSIC, true)
                    .apply();
        } else {
            customDockKeys.clear();
            customDockKeys.addAll(DockCustomizer.loadDockKeys(prefs));
            dockWidthDp = DockCustomizer.clampDockWidthDp(
                    prefs.getInt(DockCustomizer.KEY_DOCK_WIDTH_DP, DockCustomizer.DEFAULT_DOCK_WIDTH_DP));
        }
        android.util.DisplayMetrics dmInit = getResources().getDisplayMetrics();
        if (SplitLayoutHelper.isSmallPhysicalCarScreen(dmInit.widthPixels, dmInit.heightPixels, dmInit.density)
                && !prefs.getBoolean("dock_width_user_customized", false)) {
            dockWidthDp = 74;
        }
        splitLeftRatio = SplitLayoutHelper.loadSavedRatio(
                prefs, SplitLayoutHelper.KEY_SPLIT_LEFT_RATIO,
                SplitLayoutHelper.DEFAULT_LEFT_RATIO,
                SplitLayoutHelper.MIN_LEFT_RATIO,
                SplitLayoutHelper.MAX_LEFT_RATIO);
        splitRightTopRatio = SplitLayoutHelper.loadSavedRatio(
                prefs, SplitLayoutHelper.KEY_SPLIT_RIGHT_TOP_RATIO,
                SplitLayoutHelper.DEFAULT_RIGHT_TOP_RATIO,
                SplitLayoutHelper.MIN_RIGHT_TOP_RATIO,
                SplitLayoutHelper.MAX_RIGHT_TOP_RATIO);
        splitDualLeftRatio = SplitLayoutHelper.loadSavedRatio(
                prefs, SplitLayoutHelper.KEY_DUAL_SPLIT_RATIO,
                SplitLayoutHelper.DEFAULT_DUAL_RATIO,
                SplitLayoutHelper.MIN_DUAL_RATIO,
                SplitLayoutHelper.MAX_DUAL_RATIO);
        dualAppMode = prefs.getBoolean(SplitLayoutHelper.KEY_DUAL_APP_MODE, false);
        int rawOrder = prefs.getInt(SplitLayoutHelper.KEY_DUAL_APP_ORDER, SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT);
        dualAppOrder = (rawOrder == SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT)
                ? SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT
                : SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT;
        if (dualAppMode) {
            isRouteExpanded = true;
        }
        if (!prefs.getBoolean("split_right_v206_balanced", false)) {
            if (Math.abs(splitRightTopRatio - 0.45f) < 0.015f) {
                splitRightTopRatio = SplitLayoutHelper.DEFAULT_RIGHT_TOP_RATIO;
                prefs.edit().putFloat(SplitLayoutHelper.KEY_SPLIT_RIGHT_TOP_RATIO, splitRightTopRatio).apply();
            }
            prefs.edit().putBoolean("split_right_v206_balanced", true).apply();
        }
        SplitLayoutHelper.applyLinearWeights(cardMedia, rightWidgetsColumn, splitLeftRatio);
        SplitLayoutHelper.applyLinearWeights(telemetryCard, cardNowPlaying, splitRightTopRatio);
        applyRightPanelVisibility(false);
        syncDashboardDualLayout(false);

        rebuildDockItems();
        setupSplitResizeHandles();
        lastCalendarDayKey = fmtDayKey.format(new Date());
        SharedPreferences ownFile = tripPrefs();
        tripTracker.loadFromPrefs(
                TripTelemetryTracker.hasSavedTrip(ownFile) ? ownFile : prefs, lastCalendarDayKey);
        updateTelemetryStatsUi();
        applyTelemetryVisibilityUi();
        // onCreate() gọi applyCockpitTheme() một lần sau khi gắn xong mọi nút, không cần tô màu trước ở đây.

        if (btnAudioRandomToggle != null) {
            btnAudioRandomToggle.setOnClickListener(v -> {
                changeRandomNext(!randomNextEnabled);
                Toast.makeText(this,
                        randomNextEnabled ? "Hết bài: Tự chuyển ngẫu nhiên (BẬT)" : "Hết bài: Phát kế tiếp theo danh sách",
                        Toast.LENGTH_SHORT).show();
            });
        }
        if (btnAudioOpenList != null) {
            btnAudioOpenList.setOnClickListener(v -> toggleSearchResultsPanel());
        }
        if (btnAudioHistory != null) {
            btnAudioHistory.setOnClickListener(v -> {
                if (playedTrackHistory.isEmpty() && !searchHistory.isEmpty()) {
                    showYouTubeHistoryPanel(HISTORY_TAB_SEARCHES);
                } else {
                    showYouTubeHistoryPanel(HISTORY_TAB_PLAYED);
                }
            });
        }
        if (btnAudioFavorite != null) {
            btnAudioFavorite.setOnClickListener(v -> toggleActiveTrackFavorite());
        }
        if (btnAudioDownloadUsb != null) {
            btnAudioDownloadUsb.setOnClickListener(v -> downloadActiveYouTubeTrackToUsb());
        }
        if (btnAudioChannel != null) {
            btnAudioChannel.setOnClickListener(v -> openActiveTrackChannel());
        }
        if (btnAudioTryVideo != null) {
            btnAudioTryVideo.setVisibility(View.GONE);
            btnAudioTryVideo.setOnClickListener(null);
        }

        mediaButtonComponent = new ComponentName(this, MediaButtonReceiver.class);
        MediaButtonReceiver.setActiveHandler(this::handleHardwareMediaKey);
        initSteeringWheelSessionOnly();

        if (imgSearchGlyph != null) {
            imgSearchGlyph.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SEARCH, 20, 0xFF54D0A6));
        }

        ImageView imgMiniRemoteBadge = findViewById(R.id.imgMiniRemoteBadge);
        imgMiniRemoteBadge.setImageDrawable(CarPlayIcons.createSquircleIcon(this, CarPlayIcons.ICON_PHONE_CARPLAY, 32));

        ImageView imgRemoteChevron = findViewById(R.id.imgRemoteChevron);
        imgRemoteChevron.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_CHEVRON, 16, 0xFF767C85));

        ImageView imgSheetPhoneIcon = findViewById(R.id.imgSheetPhoneIcon);
        imgSheetPhoneIcon.setImageDrawable(CarPlayIcons.createSquircleIcon(this, CarPlayIcons.ICON_PHONE_CARPLAY, 48));

        btnDashPrev.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PREV, 24, 0xFFA8ADB5));
        btnDashNext.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_NEXT, 24, 0xFFA8ADB5));
        if (btnDashRew != null) {
            btnDashRew.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_BACK_15, 28, 0xFFA8ADB5));
        }
        if (btnDashFwd != null) {
            btnDashFwd.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_FWD_15, 28, 0xFFA8ADB5));
        }
        if (btnStagePrev != null) {
            btnStagePrev.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PREV, 26, 0xFFE9EAEC));
        }
        if (btnStageRew != null) {
            btnStageRew.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_BACK_15, 30, 0xFFE9EAEC));
        }
        if (btnStageFwd != null) {
            btnStageFwd.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_FWD_15, 30, 0xFFE9EAEC));
        }
        if (btnStageNext != null) {
            btnStageNext.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_NEXT, 26, 0xFFE9EAEC));
        }

        iconPlay = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PLAY, 30, 0xFFFFFFFF);
        iconPause = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PAUSE, 30, 0xFFFFFFFF);
        iconDashPlayWhite = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PLAY, 25, 0xFF14161A);
        iconDashPauseWhite = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PAUSE, 25, 0xFF14161A);
        iconUpNextPlayDark = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PLAY, 20, 0xFF14161A);
        iconUpNextPauseDark = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PAUSE, 20, 0xFF14161A);
        iconMapPlayDark = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PLAY, 22, 0xFF0F172A);
        iconMapPauseDark = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PAUSE, 22, 0xFF0F172A);
        iconMapDefaultCover = CarPlayIcons.createSquircleIcon(this, CarPlayIcons.ICON_NOW_PLAYING, 68);
        if (btnMapMusicPlayPause != null) {
            btnMapMusicPlayPause.setImageDrawable(iconMapPlayDark);
        }
        if (btnMapMusicPrev != null) {
            btnMapMusicPrev.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PREV, 21, 0xFFF1F5F9));
        }
        if (btnMapMusicNext != null) {
            btnMapMusicNext.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_NEXT, 21, 0xFFF1F5F9));
        }
        if (imgMapMusicCover != null) {
            imgMapMusicCover.setImageDrawable(iconMapDefaultCover);
        }
        iconShuffleOn = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SHUFFLE, 21, 0xFF54D0A6);
        iconShuffleOff = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SHUFFLE, 21, 0xFFA8ADB5);
        iconFavOn = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HEART_FILLED, 21, 0xFF54D0A6);
        iconFavOff = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HEART_OUTLINE, 21, 0xFFE9EAEC);
        iconTopDownloadIdle = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 19, 0xFFE9EAEC);
        iconTopDownloadBusy = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 19, 0xFF54D0A6);
        iconStageDownloadIdle = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 21, 0xFFE9EAEC);
        iconStageDownloadBusy = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 21, 0xFF54D0A6);
        iconFsEnter = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_FULLSCREEN_ON, 22, 0xFFFFFFFF);
        iconFsExit = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_FULLSCREEN_OFF, 22, 0xFFFFFFFF);
        iconHomeGrid = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SQUARE_HOME, 30, 0xF5FFFFFF);
        iconHomeDash = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DASHBOARD, 30, 0xF5FFFFFF);

        btnDashPlayPause.setImageDrawable(iconDashPlayWhite);
        if (btnStagePlayPause != null) {
            btnStagePlayPause.setImageDrawable(iconDashPlayWhite);
        }
        if (btnUpNextPlay != null) {
            btnUpNextPlay.setImageDrawable(iconUpNextPlayDark);
        }
        if (btnAudioRandomToggle != null) {
            CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
            btnAudioRandomToggle.setImageDrawable(randomNextEnabled ? iconShuffleOn : iconShuffleOff);
            btnAudioRandomToggle.setBackgroundDrawable(randomNextEnabled
                    ? CockpitThemeEngine.makeRoundedRect(this, s.accentSoft, s.subCardStroke, 14)
                    : CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
        }
        if (btnAudioFavorite != null) {
            btnAudioFavorite.setImageDrawable(iconFavOff);
        }
        if (btnAudioOpenList != null) {
            btnAudioOpenList.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_PLAYLIST, 21, 0xD8FFFFFF));
        }
        if (btnAudioHistory != null) {
            btnAudioHistory.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HISTORY, 21, 0xD8FFFFFF));
        }
        if (btnAudioDownloadUsb != null) {
            btnAudioDownloadUsb.setImageDrawable(iconStageDownloadIdle);
        }
        if (btnAudioChannel != null) {
            btnAudioChannel.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_MORE, 21, 0xD8FFFFFF));
        }
        if (btnShowResults != null) {
            btnShowResults.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_PLAYLIST, 19, 0xEBFFFFFF));
        }
        if (btnYtDownloadUsb != null) {
            btnYtDownloadUsb.setImageDrawable(iconTopDownloadIdle);
        }
        if (btnMediaBack != null) {
            btnMediaBack.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_BACK_ARROW, 21, 0xFFF5E6E4));
            btnMediaBack.setOnClickListener(v -> handleMediaCardBack());
            updateMediaBackButtonUi();
        }
        if (imgTopYtLogo != null) {
            imgTopYtLogo.setImageDrawable(CarPlayIcons.createSquircleIcon(this, CarPlayIcons.ICON_NOW_PLAYING, 30));
            imgTopYtLogo.setOnClickListener(v -> returnToYouTubeHub(YT_NAV_HOME));
        }
        if (imgNavYtLogo != null) {
            imgNavYtLogo.setImageDrawable(CarPlayIcons.createSquircleIcon(this, CarPlayIcons.ICON_NOW_PLAYING, 32));
        }
        if (btnYtTopHome != null) {
            btnYtTopHome.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HOME, 19, 0xEBFFFFFF));
            btnYtTopHome.setOnClickListener(v -> returnToYouTubeHub(YT_NAV_HOME));
        }
        if (btnToggleRightPanel != null) {
            btnToggleRightPanel.setOnClickListener(v -> showRightPanelControlDialog());
            updateRightPanelToggleButtonUi();
        }
        if (btnRightPanelHide != null) {
            btnRightPanelHide.setOnClickListener(v -> {
                if (showRightTelemetryTab && !isFullscreen) {
                    setRightTabsVisible(false, showRightPlayerTab, true);
                }
            });
        }
        if (btnRightPlayerHide != null) {
            btnRightPlayerHide.setOnClickListener(v -> {
                if (showRightPlayerTab && !isFullscreen) {
                    setRightTabsVisible(showRightTelemetryTab, false, true);
                }
            });
        }
        if (btnMapToggleRight != null) {
            btnMapToggleRight.setOnClickListener(v -> showRightPanelControlDialog());
        }
        if (btnKeyboardMode != null) {
            btnKeyboardMode.setImageDrawable(
                    CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_KEYBOARD, 20, 0xFFFFFFFF));
            updateKeyboardModeButtonUi();
        }
        if (btnMapFullscreen != null) {
            btnMapFullscreen.setImageDrawable(iconFsEnter);
        }
        btnCarPlayHome.setImageDrawable(iconHomeGrid);
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void showRightPanelControlDialog() {
        String swapOrderLabel = dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT
                ? "Đổi bên: YouTube Trái ⇄ Bản đồ Phải"
                : "Đổi bên: Bản đồ Trái ⇄ YouTube Phải";
        String[] options = new String[]{
                dualAppMode ? "Chia đôi: Bản đồ + YouTube ✓" : "Chia đôi: Bản đồ + YouTube",
                swapOrderLabel,
                "Chỉ hiện Đồng hồ GPS & Tốc độ",
                "Chỉ hiện Trình phát nhạc nhanh",
                "Hiện cả 2 tab bên phải (Đ.Hồ + Nhạc)",
                "Tắt hết bảng bên phải (Mở rộng tối đa)"
        };
        int selectedIdx;
        if (dualAppMode) {
            selectedIdx = 0;
        } else {
            selectedIdx = (!showRightTelemetryTab && !showRightPlayerTab) ? 5
                    : ((showRightTelemetryTab && showRightPlayerTab) ? 4 : (showRightTelemetryTab ? 2 : 3));
        }
        showDarkChoiceDialog("Tùy chỉnh bảng bên phải", options, selectedIdx, idx -> {
            if (idx == 0) {
                enterDualAppMode(dualAppOrder, true);
            } else if (idx == 1) {
                if (dualAppMode) {
                    swapDualAppSides(true);
                } else {
                    int nextOrder = (dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT)
                            ? SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT
                            : SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT;
                    enterDualAppMode(nextOrder, true);
                }
            } else if (idx == 2) {
                setRightTabsVisible(true, false, true);
            } else if (idx == 3) {
                setRightTabsVisible(false, true, true);
            } else if (idx == 4) {
                setRightTabsVisible(true, true, true);
            } else if (idx == 5) {
                setRightTabsVisible(false, false, true);
            }
        });
    }

    private void setRightTabsVisible(boolean telemetryVisible, boolean playerVisible, boolean savePref) {
        if (sideKeyboardVisible) {
            hideOneSideKeyboard();
        }
        dualAppMode = false;
        showRightTelemetryTab = telemetryVisible;
        showRightPlayerTab = playerVisible;
        rightPanelVisible = showRightTelemetryTab || showRightPlayerTab;
        if (rightPanelVisible && isFullscreen) {
            setFullscreen(false);
        }
        if (savePref) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(SplitLayoutHelper.KEY_DUAL_APP_MODE, false)
                    .apply();
        }
        applyRightPanelVisibility(savePref);
        syncDashboardDualLayout(false);
    }

    private void enterDualAppMode(int order, boolean savePrefs) {
        if (sideKeyboardVisible) {
            hideOneSideKeyboard();
        }
        if (isShowingAppGrid) showAppGridPage(false);
        if (isShowingWallpaperPicker) showWallpaperPickerPage(false, false);
        if (isFullscreen) isFullscreen = false;
        dualAppMode = true;
        dualAppOrder = (order == SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT)
                ? SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT
                : SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT;
        isRouteExpanded = true;
        if (activeRoute == null) {
            seedLastKnownLocation();
            if (bigRouteView != null) {
                bigRouteView.setRoute(null);
                bigRouteView.updateCarPosition(lastCarLat, lastCarLon, lastCarBearing, 0, hasLastGpsFix);
            }
            maybeRefreshRoadAndSpeedLimitAsync(lastCarLat, lastCarLon, true);
            updateCurrentRoadBannerUi();
            updateMapSpeedLimitStripUi();
        }
        syncSearchBarMode(false);
        syncDashboardDualLayout(savePrefs);
        updateMapChromeButtons();
        updateRightPanelToggleButtonUi();
        updateAudioStageUi();
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
        updateYouTubeGridColumnsDeferred();
        if (layoutRouteExpanded != null) {
            layoutRouteExpanded.post(this::updateAdaptiveMapHudLayout);
        }
    }

    private void swapDualAppSides(boolean savePrefs) {
        int nextOrder = (dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT)
                ? SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT
                : SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT;
        if (!dualAppMode) {
            enterDualAppMode(nextOrder, savePrefs);
            return;
        }
        dualAppOrder = nextOrder;
        syncDashboardDualLayout(savePrefs);
        updateRightPanelToggleButtonUi();
        updateMapChromeButtons();
        updateYouTubeGridColumnsDeferred();
        if (layoutRouteExpanded != null) {
            layoutRouteExpanded.post(this::updateAdaptiveMapHudLayout);
        }
        Toast.makeText(this,
                dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT
                        ? "Bản đồ Trái • YouTube Phải"
                        : "YouTube Trái • Bản đồ Phải",
                Toast.LENGTH_SHORT).show();
    }

    private void exitDualAppMode(boolean stayOnMap, boolean showRightWidgets, boolean savePrefs) {
        dualAppMode = false;
        isRouteExpanded = stayOnMap;
        rightPanelVisible = showRightWidgets;
        if (!showRightWidgets) {
            showRightTelemetryTab = false;
            showRightPlayerTab = false;
        } else if (!showRightTelemetryTab && !showRightPlayerTab) {
            showRightTelemetryTab = true;
            showRightPlayerTab = true;
        }
        if (savePrefs) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(SplitLayoutHelper.KEY_DUAL_APP_MODE, false)
                    .putBoolean(KEY_RIGHT_PANEL_VISIBLE, rightPanelVisible)
                    .putBoolean(KEY_RIGHT_TAB_TELEMETRY, showRightTelemetryTab)
                    .putBoolean(KEY_RIGHT_TAB_PLAYER, showRightPlayerTab)
                    .apply();
        }
        syncSearchBarMode(stayOnMap);
        applyRightPanelVisibility(false);
        syncDashboardDualLayout(false);
        if (!stayOnMap) {
            landOnMusicAfterMapCollapse();
        } else {
            updateMapChromeButtons();
            updateAudioStageUi();
            updateYouTubeTopBarReturnHomeUi();
            updateDockHighlights();
        }
        updateYouTubeGridColumnsDeferred();
    }

    /**
     * Reorders ONLY cardMap and spacerCards around cardMedia inside layoutDashboard so
     * cardMedia (and ExoPlayer/PlayerView) is NEVER detached from the window on API 16+.
     */
    private void syncDashboardDualLayout(boolean savePrefs) {
        if (savePrefs) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(SplitLayoutHelper.KEY_DUAL_APP_MODE, dualAppMode)
                    .putInt(SplitLayoutHelper.KEY_DUAL_APP_ORDER, dualAppOrder)
                    .apply();
        }
        if (!(layoutDashboard instanceof LinearLayout) || cardMedia == null || cardMap == null || spacerCards == null) {
            return;
        }
        LinearLayout dash = (LinearLayout) layoutDashboard;
        if (sideKeyboardVisible) {
            cardMap.setVisibility(View.GONE);
            if (layoutRouteExpanded != null) layoutRouteExpanded.setVisibility(View.GONE);
            cardMedia.setVisibility(View.VISIBLE);
            return;
        }

        if (isFullscreen) {
            if (rightWidgetsColumn != null) rightWidgetsColumn.setVisibility(View.GONE);
            spacerCards.setVisibility(View.GONE);
            boolean showMapFull = dualAppMode || isRouteExpanded;
            cardMap.setVisibility(showMapFull ? View.VISIBLE : View.GONE);
            if (layoutRouteExpanded != null) {
                layoutRouteExpanded.setVisibility(showMapFull ? View.VISIBLE : View.GONE);
            }
            cardMedia.setVisibility(showMapFull ? View.GONE : View.VISIBLE);
            View activeFull = showMapFull ? cardMap : cardMedia;
            if (activeFull.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams flp = (LinearLayout.LayoutParams) activeFull.getLayoutParams();
                flp.weight = 10f;
                activeFull.setLayoutParams(flp);
            }
            return;
        }

        if (dualAppMode) {
            if (rightWidgetsColumn != null) rightWidgetsColumn.setVisibility(View.GONE);
            cardMedia.setVisibility(View.VISIBLE);
            cardMap.setVisibility(View.VISIBLE);
            if (layoutRouteExpanded != null) layoutRouteExpanded.setVisibility(View.VISIBLE);
            spacerCards.setVisibility(View.VISIBLE);
            if (layoutMediaTopBar != null) layoutMediaTopBar.setVisibility(View.VISIBLE);
            if (searchBar != null) searchBar.setVisibility(View.VISIBLE);

            int mediaIdx = dash.indexOfChild(cardMedia);
            int mapIdx = dash.indexOfChild(cardMap);
            int spacerIdx = dash.indexOfChild(spacerCards);
            if (dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT) {
                if (mapIdx != mediaIdx - 2 || spacerIdx != mediaIdx - 1) {
                    dash.removeView(cardMap);
                    dash.removeView(spacerCards);
                    int curMediaIdx = dash.indexOfChild(cardMedia);
                    dash.addView(cardMap, Math.max(0, curMediaIdx));
                    dash.addView(spacerCards, Math.max(0, curMediaIdx + 1));
                }
                SplitLayoutHelper.applyLinearWeights(cardMap, cardMedia, splitDualLeftRatio);
            } else {
                if (spacerIdx != mediaIdx + 1 || mapIdx != mediaIdx + 2) {
                    dash.removeView(cardMap);
                    dash.removeView(spacerCards);
                    int curMediaIdx = dash.indexOfChild(cardMedia);
                    dash.addView(spacerCards, curMediaIdx + 1);
                    dash.addView(cardMap, curMediaIdx + 2);
                }
                SplitLayoutHelper.applyLinearWeights(cardMedia, cardMap, splitDualLeftRatio);
            }
            return;
        }

        // Standard single-app + rightWidgetsColumn mode: ensure [cardMedia, spacerCards, rightWidgetsColumn]
        int mediaIdx = dash.indexOfChild(cardMedia);
        int spacerIdx = dash.indexOfChild(spacerCards);
        if (spacerIdx != mediaIdx + 1) {
            dash.removeView(spacerCards);
            int curMediaIdx = dash.indexOfChild(cardMedia);
            dash.addView(spacerCards, curMediaIdx + 1);
        }

        boolean showMap = isRouteExpanded;
        cardMap.setVisibility(showMap ? View.VISIBLE : View.GONE);
        if (layoutRouteExpanded != null) {
            layoutRouteExpanded.setVisibility(showMap ? View.VISIBLE : View.GONE);
        }
        cardMedia.setVisibility(showMap ? View.GONE : View.VISIBLE);
        if (layoutMediaTopBar != null) {
            layoutMediaTopBar.setVisibility(View.VISIBLE);
        }
        if (searchBar != null) {
            searchBar.setVisibility(View.VISIBLE);
        }
        int rightVis = rightPanelVisible ? View.VISIBLE : View.GONE;
        if (rightWidgetsColumn != null) rightWidgetsColumn.setVisibility(rightVis);
        spacerCards.setVisibility(rightVis);

        View activeLeft = showMap ? cardMap : cardMedia;
        if (rightPanelVisible && rightWidgetsColumn != null) {
            SplitLayoutHelper.applyLinearWeights(activeLeft, rightWidgetsColumn, splitLeftRatio);
        } else if (activeLeft.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) activeLeft.getLayoutParams();
            lp.weight = 10f;
            activeLeft.setLayoutParams(lp);
        }
    }

    private String getRightPanelShortLabel() {
        if (isFullscreen) {
            return "Bật phải";
        }
        if (dualAppMode) {
            return dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT ? "BĐ | YT" : "YT | BĐ";
        }
        if (!showRightTelemetryTab && !showRightPlayerTab) {
            return "Bật phải";
        }
        if (showRightTelemetryTab && showRightPlayerTab) {
            return "Phải: 2 tab";
        }
        return showRightTelemetryTab ? "Phải: Đ.Hồ" : "Phải: Nhạc";
    }

    private void applyRightPanelVisibility(boolean savePref) {
        rightPanelVisible = showRightTelemetryTab || showRightPlayerTab;
        if (savePref) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_RIGHT_PANEL_VISIBLE, rightPanelVisible)
                    .putBoolean(KEY_RIGHT_TAB_TELEMETRY, showRightTelemetryTab)
                    .putBoolean(KEY_RIGHT_TAB_PLAYER, showRightPlayerTab)
                    .apply();
        }
        if (!isFullscreen && !sideKeyboardVisible && !dualAppMode) {
            int colVis = rightPanelVisible ? View.VISIBLE : View.GONE;
            if (rightWidgetsColumn != null) rightWidgetsColumn.setVisibility(colVis);
            if (spacerCards != null) spacerCards.setVisibility(colVis);
            if (rightPanelVisible) {
                if (telemetryCard != null) {
                    telemetryCard.setVisibility(showRightTelemetryTab ? View.VISIBLE : View.GONE);
                }
                if (cardNowPlaying != null) {
                    cardNowPlaying.setVisibility(showRightPlayerTab ? View.VISIBLE : View.GONE);
                }
                if (spacerRightCards != null) {
                    spacerRightCards.setVisibility((showRightTelemetryTab && showRightPlayerTab) ? View.VISIBLE : View.GONE);
                }
                if (showRightTelemetryTab && showRightPlayerTab) {
                    SplitLayoutHelper.applyLinearWeights(telemetryCard, cardNowPlaying, splitRightTopRatio);
                } else if (showRightTelemetryTab && telemetryCard != null
                        && telemetryCard.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) telemetryCard.getLayoutParams();
                    lp.weight = 10f;
                    telemetryCard.setLayoutParams(lp);
                } else if (showRightPlayerTab && cardNowPlaying != null
                        && cardNowPlaying.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cardNowPlaying.getLayoutParams();
                    lp.weight = 10f;
                    cardNowPlaying.setLayoutParams(lp);
                }
            }
        }
        updateRightPanelToggleButtonUi();
        updateMapChromeButtons();
        if (rightWidgetsColumn != null) {
            rightWidgetsColumn.post(() -> {
                updateAdaptiveRightColumnMetrics();
                updateAudioStageUi();
            });
        }
        updateYouTubeGridColumnsDeferred();
        if (isRouteExpanded && layoutRouteExpanded != null) {
            layoutRouteExpanded.post(this::updateAdaptiveMapHudLayout);
        }
    }

    private void updateYouTubeGridColumnsDeferred() {
        if (gridYtHomeFeed != null) {
            gridYtHomeFeed.post(() -> {
                updateYouTubeGridColumns();
                updateAdaptiveRightColumnMetrics();
                if (isRouteExpanded) {
                    updateAdaptiveMapHudLayout();
                }
            });
        }
    }

    /** Adapts right telemetry/player card proportions cleanly for 2-tab split, Solo Speed, and Solo Music modes. */
    private void updateAdaptiveRightColumnMetrics() {
        if (rightWidgetsColumn == null || !rightPanelVisible || isFullscreen) return;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float d = dm.density > 0f ? dm.density : 1f;
        int wPx = rightWidgetsColumn.getWidth();
        if (wPx <= 0) {
            float availRatio = Math.max(0.24f, 1f - splitLeftRatio);
            wPx = Math.round((dm.widthPixels - CarPlayIcons.dp(this, dockWidthDp + 28)) * availRatio);
        }
        int hPx = rightWidgetsColumn.getHeight();
        if (hPx <= 0) {
            hPx = Math.max(240, dm.heightPixels - CarPlayIcons.dp(this, 24));
        }
        int rightColDp = Math.round(wPx / d);
        int rightColHdp = Math.round(hPx / d);
        boolean spacious = rightColDp >= 185;
        boolean soloTelemetry = showRightTelemetryTab && !showRightPlayerTab;
        boolean soloPlayer = !showRightTelemetryTab && showRightPlayerTab;
        boolean tallSolo = rightColHdp >= 430;

        // 1. Telemetry Card Metrics (balanced in 2-tab, spacious & gap-free in Solo Speed mode)
        if (txtGpsStatus != null) {
            txtGpsStatus.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    soloTelemetry ? (tallSolo ? 12.5f : 10.5f) : 10.5f);
        }
        int[] lblIds = {R.id.lblTripDist, R.id.lblTodayDist, R.id.lblDriveTime, R.id.lblAvgSpeed};
        for (int id : lblIds) {
            TextView tv = findViewById(id);
            if (tv != null) {
                float sp = soloTelemetry ? (spacious ? 11.0f : 9.5f) : (spacious ? 9.0f : 7.5f);
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
            }
        }
        TextView[] valTvs = {txtTripDist, txtTodayDist, txtDriveTime, txtAvgSpeed};
        for (TextView tv : valTvs) {
            if (tv != null) {
                float sp = soloTelemetry ? (tallSolo ? 17.5f : 14.5f) : (spacious ? 12.5f : 11.0f);
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
            }
        }
        int[] tileIds = {R.id.btnResetTripDist, R.id.btnResetTodayDist, R.id.btnResetDriveTime, R.id.btnResetAvgSpeed};
        int tileH = CarPlayIcons.dp(this, soloTelemetry
                ? (rightColHdp >= 560 ? 64 : (tallSolo ? 52 : 42))
                : (spacious ? 30 : 26));
        for (int id : tileIds) {
            View v = findViewById(id);
            if (v != null && v.getLayoutParams() != null) {
                v.getLayoutParams().height = tileH;
                v.requestLayout();
            }
        }
        int[] resetIds = {R.id.resetTripIcon, R.id.resetTodayIcon, R.id.resetDriveIcon, R.id.resetAvgIcon};
        int resetSize = CarPlayIcons.dp(this, soloTelemetry ? 13 : 10);
        for (int id : resetIds) {
            View rv = findViewById(id);
            if (rv != null && rv.getLayoutParams() != null && rv.getLayoutParams().width != resetSize) {
                rv.getLayoutParams().width = resetSize;
                rv.getLayoutParams().height = resetSize;
                rv.requestLayout();
            }
        }
        if (colTripLeft != null && colTripLeft.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) colTripLeft.getLayoutParams();
            mlp.topMargin = CarPlayIcons.dp(this, soloTelemetry ? (tallSolo ? 10 : 5) : 2);
            colTripLeft.setLayoutParams(mlp);
        }
        if (colTripRight != null && colTripRight.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) colTripRight.getLayoutParams();
            mlp.topMargin = CarPlayIcons.dp(this, soloTelemetry ? (tallSolo ? 8 : 5) : 2);
            colTripRight.setLayoutParams(mlp);
        }
        View remoteCard = findViewById(R.id.btnRemoteCard);
        if (remoteCard != null) {
            if (remoteCard.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) remoteCard.getLayoutParams();
                mlp.topMargin = CarPlayIcons.dp(this, soloTelemetry ? (tallSolo ? 10 : 5) : 2);
                remoteCard.setLayoutParams(mlp);
            }
            remoteCard.setMinimumHeight(CarPlayIcons.dp(this, soloTelemetry ? (tallSolo ? 46 : 36) : 28));
            TextView rTitle = findViewById(R.id.txtRemoteTitle);
            if (rTitle != null) {
                rTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                        (soloTelemetry && rightColDp >= 250) ? 13.0f : 11.5f);
            }
        }
        if (btnDashOpenMap instanceof Button) {
            Button b = (Button) btnDashOpenMap;
            b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, soloTelemetry ? 11.5f : (spacious ? 10.5f : 9.5f));
            b.setPadding(CarPlayIcons.dp(this, soloTelemetry ? 10 : (spacious ? 9 : 4)), 0,
                    CarPlayIcons.dp(this, soloTelemetry ? 10 : (spacious ? 9 : 4)), 0);
            if (b.getLayoutParams() != null) {
                b.getLayoutParams().height = CarPlayIcons.dp(this, soloTelemetry ? 28 : (spacious ? 26 : 23));
                b.requestLayout();
            }
        }
        if (btnRightPanelHide != null) {
            btnRightPanelHide.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, soloTelemetry ? 11.5f : (spacious ? 10.5f : 9.5f));
            btnRightPanelHide.setPadding(CarPlayIcons.dp(this, soloTelemetry ? 9 : (spacious ? 8 : 4)), 0,
                    CarPlayIcons.dp(this, soloTelemetry ? 9 : (spacious ? 8 : 4)), 0);
            if (btnRightPanelHide.getLayoutParams() != null) {
                btnRightPanelHide.getLayoutParams().height = CarPlayIcons.dp(this, soloTelemetry ? 28 : (spacious ? 26 : 23));
                btnRightPanelHide.requestLayout();
            }
        }

        // 2. Now Playing Card Metrics (Vinyl showcase + bold controls when Solo Music mode)
        boolean showSoloVinyl = soloPlayer && rightColHdp >= 350;
        if (layoutRightSoloArt != null) {
            layoutRightSoloArt.setVisibility(showSoloVinyl ? View.VISIBLE : View.GONE);
        }
        if (vinylRightSolo != null && showSoloVinyl) {
            int maxSquareDp = Math.min(Math.round(rightColDp * 0.68f), Math.round(rightColHdp * 0.34f));
            int discDp = Math.max(84, Math.min(182, maxSquareDp));
            int discPx = CarPlayIcons.dp(this, discDp);
            if (vinylRightSolo.getLayoutParams() != null && (vinylRightSolo.getLayoutParams().width != discPx
                    || vinylRightSolo.getLayoutParams().height != discPx)) {
                vinylRightSolo.getLayoutParams().width = discPx;
                vinylRightSolo.getLayoutParams().height = discPx;
                vinylRightSolo.requestLayout();
            }
        }
        if (spacerNpMid != null && spacerNpMid.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) spacerNpMid.getLayoutParams();
            lp.weight = showSoloVinyl ? 0f : 1f;
            lp.height = showSoloVinyl ? CarPlayIcons.dp(this, 8) : 0;
            spacerNpMid.setLayoutParams(lp);
        }
        if (spacerNpBottom != null && spacerNpBottom.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) spacerNpBottom.getLayoutParams();
            lp.weight = showSoloVinyl ? 0f : 1f;
            lp.height = showSoloVinyl ? CarPlayIcons.dp(this, 10) : 0;
            spacerNpBottom.setLayoutParams(lp);
        }
        if (txtNowPlayingTitle != null) {
            txtNowPlayingTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    soloPlayer ? (tallSolo ? 16.0f : 14.0f) : (spacious ? 13.0f : 11.5f));
        }
        if (txtNowPlayingSub != null) {
            txtNowPlayingSub.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    soloPlayer ? (tallSolo ? 12.5f : 11.5f) : (spacious ? 10.5f : 9.5f));
        }
        if (waveNowPlaying != null && waveNowPlaying.getLayoutParams() != null) {
            int waveH = CarPlayIcons.dp(this, soloPlayer ? (tallSolo ? 24 : 16) : 10);
            if (waveNowPlaying.getLayoutParams().height != waveH) {
                waveNowPlaying.getLayoutParams().height = waveH;
                waveNowPlaying.requestLayout();
            }
        }
        if (progressNowPlaying != null && progressNowPlaying.getLayoutParams() != null) {
            int sbH = CarPlayIcons.dp(this, soloPlayer ? 18 : 12);
            if (progressNowPlaying.getLayoutParams().height != sbH) {
                progressNowPlaying.getLayoutParams().height = sbH;
                progressNowPlaying.requestLayout();
            }
        }
        if (txtTimeCur != null) {
            txtTimeCur.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, soloPlayer ? 11.5f : 9.0f);
        }
        if (txtTimeDur != null) {
            txtTimeDur.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, soloPlayer ? 11.5f : 9.0f);
        }
        int navPlayDp = soloPlayer ? (tallSolo ? 52 : 42) : 30;
        int navSideDp = soloPlayer ? (tallSolo ? 38 : 32) : 26;
        if (btnDashPlayPause != null && btnDashPlayPause.getLayoutParams() != null) {
            int px = CarPlayIcons.dp(this, navPlayDp);
            if (btnDashPlayPause.getLayoutParams().width != px) {
                btnDashPlayPause.getLayoutParams().width = px;
                btnDashPlayPause.getLayoutParams().height = px;
                int pad = CarPlayIcons.dp(this, soloPlayer ? 12 : 7);
                btnDashPlayPause.setPadding(pad, pad, pad, pad);
                btnDashPlayPause.requestLayout();
            }
        }
        ImageView[] sideBtns = {btnDashPrev, btnDashRew, btnDashFwd, btnDashNext};
        int sidePx = CarPlayIcons.dp(this, navSideDp);
        for (ImageView sb : sideBtns) {
            if (sb != null && sb.getLayoutParams() != null && sb.getLayoutParams().height != sidePx) {
                sb.getLayoutParams().height = sidePx;
                sb.requestLayout();
            }
        }
        Button[] npHeaderBtns = {btnBtMix, btnBgAudio, btnRightPlayerHide};
        for (Button b : npHeaderBtns) {
            if (b == null) continue;
            b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    (soloPlayer && rightColDp >= 250) ? 10.5f : 9.2f);
            int npPad = CarPlayIcons.dp(this, (soloPlayer && rightColDp >= 250) ? 9 : (spacious ? 5 : 4));
            b.setPadding(npPad, 0, npPad, 0);
            if (b.getLayoutParams() != null) {
                b.getLayoutParams().height = CarPlayIcons.dp(this, soloPlayer ? 28 : (spacious ? 24 : 21));
                b.requestLayout();
            }
        }
        int[] presetIds = {R.id.btnPresetVpop, R.id.btnPresetRemix, R.id.btnPresetChill, R.id.btnPresetBolero};
        int presetH = CarPlayIcons.dp(this, soloPlayer ? (tallSolo ? 38 : 31) : (spacious ? 28 : 22));
        for (int id : presetIds) {
            View pv = findViewById(id);
            if (pv instanceof Button) {
                ((Button) pv).setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                        soloPlayer ? (tallSolo ? 12.0f : 11.0f) : (spacious ? 10.5f : 9.0f));
                if (pv.getLayoutParams() != null && pv.getLayoutParams().height != presetH) {
                    pv.getLayoutParams().height = presetH;
                    pv.requestLayout();
                }
            }
        }
    }

    private void updateYouTubeGridColumns() {
        // Yêu cầu hiển thị danh sách YouTube thành 1 hàng (1 cột) rõ ràng trên màn ô tô
        int desiredCols = 1;
        if (gridYtHomeFeed != null && gridYtHomeFeed.getNumColumns() != desiredCols) {
            gridYtHomeFeed.setNumColumns(desiredCols);
        }
        if (gridSearchResults != null && gridSearchResults.getNumColumns() != desiredCols) {
            gridSearchResults.setNumColumns(desiredCols);
        }
        View scrollNav = findViewById(R.id.scrollYtNavRail);
        if (scrollNav != null && scrollNav.getLayoutParams() != null) {
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            float d = dm.density > 0f ? dm.density : 1f;
            int hDp = Math.round(dm.heightPixels / d);
            int targetNavH = CarPlayIcons.dp(this, hDp < 350 ? 48 : 54);
            if (scrollNav.getLayoutParams().height != targetNavH) {
                scrollNav.getLayoutParams().height = targetNavH;
                scrollNav.requestLayout();
            }
        }
    }

    private void updateRightPanelToggleButtonUi() {
        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        boolean shown = (rightPanelVisible || dualAppMode) && !isFullscreen;
        if (btnToggleRightPanel != null) {
            btnToggleRightPanel.setText(getRightPanelShortLabel());
            if (dualAppMode && !isFullscreen) {
                btnToggleRightPanel.setTextColor(0xFFFFFFFF);
                btnToggleRightPanel.setBackgroundDrawable(
                        CockpitThemeEngine.makeInteractiveRect(this, 0xFF0A84FF, 0xFF0066CC, 0x55FFFFFF, 14));
            } else {
                btnToggleRightPanel.setTextColor(shown ? s.textPrimary : s.accentInk);
                btnToggleRightPanel.setBackgroundDrawable(shown
                        ? CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14)
                        : CockpitThemeEngine.makeInteractiveRect(this, s.accent, s.accent, 0, 14));
            }
        }
        if (btnRightPanelHide != null) {
            btnRightPanelHide.setText("Tắt");
            btnRightPanelHide.setTextColor(s.textPrimary);
            btnRightPanelHide.setBackgroundDrawable(
                    CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
        }
        if (btnRightPlayerHide != null) {
            btnRightPlayerHide.setText("Tắt");
            btnRightPlayerHide.setTextColor(s.textPrimary);
            btnRightPlayerHide.setBackgroundDrawable(
                    CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 11));
        }
    }

    private void updateDockHighlights() {
        boolean sheetOpen = layoutRemoteSheet.getVisibility() == View.VISIBLE;
        boolean onDash = !isShowingAppGrid && !isShowingWallpaperPicker && !sheetOpen;
        boolean mapActive = onDash && (dualAppMode || isRouteExpanded);
        boolean ytActive = onDash && (dualAppMode || !isRouteExpanded);
        for (int i = 0; i < dockItemViews.size() && i < customDockKeys.size(); i++) {
            ImageView iv = dockItemViews.get(i);
            String key = customDockKeys.get(i);
            boolean active = false;
            if (DockCustomizer.KEY_MAP.equals(key)) {
                active = mapActive;
            } else if (DockCustomizer.KEY_MUSIC.equals(key)) {
                active = ytActive;
            } else if (DockCustomizer.KEY_REMOTE.equals(key)) {
                active = sheetOpen;
            } else if (DockCustomizer.KEY_WALLPAPER.equals(key)) {
                active = isShowingWallpaperPicker && !sheetOpen;
            }
            if (DockCustomizer.KEY_CALENDAR.equals(key) && !active) {
                iv.setAlpha(0.95f);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB_MR1) {
                    iv.setScaleX(1.0f);
                    iv.setScaleY(1.0f);
                }
            } else {
                setDockIconActive(iv, active);
            }
        }
        btnCarPlayHome.setImageDrawable((isShowingAppGrid || isShowingWallpaperPicker) ? iconHomeDash : iconHomeGrid);
    }

    private static void setDockIconActive(View iconView, boolean active) {
        if (iconView == null) return;
        iconView.setAlpha(active ? 1.0f : 0.90f);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB_MR1) {
            iconView.setScaleX(1.0f);
            iconView.setScaleY(1.0f);
        }
    }

    private void showAppGridPage(boolean showGrid) {
        if (isShowingWallpaperPicker) {
            hideWallpaperPickerLayoutOnly();
        }
        if (showGrid && isFullscreen) {
            setFullscreen(false);
        }
        isShowingAppGrid = showGrid;
        layoutDashboard.setVisibility(showGrid ? View.GONE : View.VISIBLE);
        layoutAppGrid.setVisibility(showGrid ? View.VISIBLE : View.GONE);
        if (showGrid) {
            hideKeyboard();
            startLoadingGridApps();
            if (!gridTiles.isEmpty()) {
                if (carPlayGridStage.getChildCount() == 0) {
                    setGridPage(currentGridPage, 0);
                }
                carPlayGridStage.post(() -> {
                    if (isShowingAppGrid && !gridTiles.isEmpty()) {
                        setGridPage(currentGridPage, 0);
                    }
                });
            }
        } else {
            if (gridReorderMode) {
                setGridReorderMode(false);
            }
            clearHiddenGridMemory();
        }
        // Đang xem lưới app mà bài hát đổi thì đĩa nhạc bị ẩn đi: quay lại phải cho hiện, không thì khung nhạc trống trơn.
        updateAudioStageUi();
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void hideWallpaperPickerLayoutOnly() {
        isShowingWallpaperPicker = false;
        if (layoutWallpaperPicker != null) {
            layoutWallpaperPicker.setVisibility(View.GONE);
            layoutWallpaperPicker.removeAllViews();
        }
    }

    private void showWallpaperPickerPage(boolean show, boolean returnToGrid) {
        if (!show) {
            hideWallpaperPickerLayoutOnly();
            showAppGridPage(wallpaperReturnToGrid);
            return;
        }
        if (isFullscreen) {
            setFullscreen(false);
        }
        wallpaperReturnToGrid = returnToGrid;
        isShowingWallpaperPicker = true;
        isShowingAppGrid = false;
        hideKeyboard();
        layoutDashboard.setVisibility(View.GONE);
        layoutAppGrid.setVisibility(View.GONE);
        clearHiddenGridMemory();
        if (layoutWallpaperPicker != null) {
            layoutWallpaperPicker.setVisibility(View.VISIBLE);
            WallpaperPickerHelper.buildIntoContainer(
                    this,
                    layoutWallpaperPicker,
                    wallpaperView.getThemeIndex(),
                    wallpaperView.isDarkVariant(),
                    new WallpaperPickerHelper.Callback() {
                        @Override
                        public void onWallpaperSelected(int themeIndex, boolean darkVariant) {
                            wallpaperDarkVariant = darkVariant;
                            wallpaperView.setTheme(themeIndex, darkVariant);
                            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                    .edit()
                                    .putInt(KEY_WALLPAPER_THEME, wallpaperView.getThemeIndex())
                                    .putBoolean(KEY_WALLPAPER_DARK, darkVariant)
                                    .apply();
                        }

                        @Override
                        public void onCloseRequested() {
                            showWallpaperPickerPage(false, false);
                        }
                    });
        }
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void clearHiddenGridMemory() {
        if (carPlayGridStage != null) {
            carPlayGridStage.removeAllViews();
        }
        for (int i = 0; i < gridTiles.size(); i++) {
            gridTiles.get(i).cachedIcon = null;
        }
    }

    private void enableImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            );
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            );
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enableImmersiveMode();
            SystemKeyboardGuard.putAwayLeftover(this);
        }
    }

    private void startGpsUpdates() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                txtGpsStatus.setText("Chờ cấp quyền GPS...");
                dotGps.setBackgroundResource(R.drawable.bg_dot_amber);
                if (!askedLocationPermission) {
                    askedLocationPermission = true;
                    if (!hasLocalMediaPermission()) {
                        requestPermissions(new String[]{
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.READ_EXTERNAL_STORAGE
                        }, REQ_LOCATION_PERM);
                    } else {
                        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOCATION_PERM);
                    }
                }
                return;
            }
        }
        if (locationManager == null) {
            txtGpsStatus.setText("Thiết bị không có GPS");
            dotGps.setBackgroundResource(R.drawable.bg_dot_red);
            return;
        }
        try {
            seedLastKnownLocation();
            List<String> providers = locationManager.getAllProviders();
            if (providers == null || !providers.contains(LocationManager.GPS_PROVIDER)) {
                txtGpsStatus.setText("Không tìm thấy GPS");
                dotGps.setBackgroundResource(R.drawable.bg_dot_red);
                return;
            }
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                if (hasLastGpsFix) {
                    txtGpsStatus.setText("GPS sẵn sàng");
                    dotGps.setBackgroundResource(R.drawable.bg_dot_green);
                } else {
                    txtGpsStatus.setText("Đang dò tín hiệu GPS...");
                    dotGps.setBackgroundResource(R.drawable.bg_dot_amber);
                }
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER, 800L, 0f, gpsListener);
            } else {
                txtGpsStatus.setText("GPS đang tắt");
                dotGps.setBackgroundResource(R.drawable.bg_dot_red);
            }
        } catch (SecurityException e) {
            txtGpsStatus.setText("Thiếu quyền vị trí GPS");
            dotGps.setBackgroundResource(R.drawable.bg_dot_red);
        } catch (Exception e) {
            txtGpsStatus.setText("GPS không khả dụng");
            dotGps.setBackgroundResource(R.drawable.bg_dot_red);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION_PERM && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startGpsUpdates();
            if (hasLocalMediaPermission()) {
                rescanStorageNow();
            }
        } else if (requestCode == REQ_BT_PERM && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            showBluetoothManagerDialog();
        } else if (requestCode == REQ_STORAGE_PERM) {
            YouTubeResolver.SearchItem resumeDl = pendingUsbDownloadItem;
            pendingUsbDownloadItem = null;
            if (hasLocalMediaPermission()) {
                loadLocalMediaAsync(resumeDl == null);
                rescanStorageNow();
                if (resumeDl != null) {
                    downloadYouTubeItemToUsb(resumeDl);
                    return;
                }
            } else {
                if (resumeDl != null) {
                    downloadYouTubeItemToUsb(resumeDl);
                    return;
                }
                Toast.makeText(this, "Cần cấp quyền bộ nhớ để hiện nhạc & video tải về", Toast.LENGTH_SHORT).show();
            }
            showYouTubeHistoryPanel(HISTORY_TAB_LOCAL);
        }
    }

    private void stopGpsUpdates() {
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(gpsListener);
            } catch (Exception ignored) {
            }
        }
    }

    private static boolean isSoftwareCodecInfo(MediaCodecInfo info) {
        if (info == null) return false;
        String name = info.name != null ? info.name.toLowerCase(Locale.ROOT) : "";
        if (name.startsWith("omx.google.") || name.startsWith("c2.android.") || name.startsWith("omx.ffmpeg.")) {
            return true;
        }
        return !MimeTypes.isVideo(info.mimeType) && info.softwareOnly;
    }

    private static final MediaCodecSelector SOFTWARE_FIRST_CODEC_SELECTOR =
            (mimeType, requiresSecureDecoder, requiresTunnelingDecoder) -> {
                List<MediaCodecInfo> raw = MediaCodecSelector.DEFAULT.getDecoderInfos(
                        mimeType, requiresSecureDecoder, requiresTunnelingDecoder);
                if (!MimeTypes.isVideo(mimeType)) {
                    return raw;
                }
                List<MediaCodecInfo> sw = new ArrayList<>();
                for (MediaCodecInfo info : raw) {
                    if (isSoftwareCodecInfo(info)) {
                        sw.add(info);
                    }
                }
                return sw.isEmpty() ? raw : sw;
            };

    private PlayerView getActivePlayerView() {
        boolean useTex = activeCompatTier >= COMPAT_TIER_SW_TEXTURE && playerViewTexture != null;
        return useTex ? playerViewTexture : playerView;
    }

    /**
     * Chỉ chuẩn bị phần lắng nghe. Bản thân ExoPlayer được tạo khi phát bài đầu tiên (warmUpPlayer) và hai khung
     * hình video chỉ nạp khi mở video trên USB, vì nhạc YouTube không dùng tới chúng.
     */
    private void setupPlayer() {
        exoDoubleTapDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                PlayerView pv = getActivePlayerView();
                if (webEngineActive || player == null || pv == null) return false;
                boolean rewind = e.getX() < (pv.getWidth() * 0.45f);
                boolean forward = e.getX() > (pv.getWidth() * 0.55f);
                if (!rewind && !forward) return false;
                long delta = rewind ? -10000L : 10000L;
                long dur = player.getDuration() > 0 ? player.getDuration() : Long.MAX_VALUE;
                long target = Math.max(0L, Math.min(dur, player.getCurrentPosition() + delta));
                player.seekTo(target);
                showSeekBadge(rewind ? "↺ -10s" : "+10s ↻");
                return true;
            }
        });

        exoPlayerListener = new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (!webEngineActive) {
                    updateNowPlayingUi();
                    updateMediaSessionState();
                }
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (webEngineActive) return;
                if (playbackState == Player.STATE_BUFFERING) {
                    progressVideo.setVisibility(View.VISIBLE);
                    dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
                } else if (playbackState == Player.STATE_READY) {
                    playbackNotice = "";
                    progressVideo.setVisibility(View.GONE);
                    dotVideo.setBackgroundResource(R.drawable.bg_dot_green);
                    layoutIdleWelcome.setVisibility(View.GONE);
                    trackConfirmedAdvancing = true;
                    consecutiveFailedTracks = 0;
                    ytReconnect.reset();
                    pendingTrack = null;
                    if (!playingLocalPlaylist) {
                        hideAllYouTubeVideoSurfaces();
                        scheduleNextTrackPrewarm();
                        if (player != null && !isPlayingLive()) {
                            updateActivePlayedTrackDurationIfMissing(player.getDuration());
                        }
                    }
                    updateYouTubeTopBarReturnHomeUi();
                    if (compatAudioOnlyActive) {
                        txtVideoStatus.setText("[Audio] " + currentTrackTitle);
                    } else {
                        txtVideoStatus.setText(currentTrackTitle);
                        if (activeCompatTier >= COMPAT_TIER_SW_SURFACE
                                && activeCompatTier <= COMPAT_TIER_SW_TEXTURE
                                && activeCompatTier != preferredCompatTier) {
                            saveCompatDecoderTier(activeCompatTier);
                        }
                    }
                    updateAudioStageUi();
                    updateAdjustmentButtonsUi();
                } else if (playbackState == Player.STATE_ENDED && !isLoadingAnotherTrack()) {
                    progressVideo.setVisibility(View.GONE);
                    boolean cutOff = !playingLocalPlaylist && !isPlayingLive() && player != null
                            && PlaybackGuard.endedTooEarly(player.getCurrentPosition(), player.getDuration());
                    lastAudioErrorDetail = cutOff ? "Bài bị cắt giữa chừng" : "";
                    if (!cutOff || !switchStreamAndContinue()) playNextTrackOrRandomRelated(false, requestSeq);
                }
                updateNowPlayingUi();
                updateMediaSessionState();
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (webEngineActive || isLoadingAnotherTrack()) return;
                lastAudioErrorDetail = describePlaybackError(error);
                if (playingLocalPlaylist) {
                    if (!compatAudioOnlyActive && !preferredAudioOnly
                            && isDecoderOrRenderFailure(error) && tryRecoverFromDecodingError(error)) {
                        return;
                    }
                    onTrackAudioUnavailable(requestSeq, lastAudioErrorDetail);
                    return;
                }
                hideAllYouTubeVideoSurfaces();
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && player != null) {
                    player.seekToDefaultPosition(); // nghe trực tiếp mà bị rớt lại quá xa: nhảy tới đoạn mới nhất
                    player.prepare();
                    return;
                }
                if (isStreamRefused(error)) {
                    if (switchStreamAndContinue()) return;
                    lastAudioErrorDetail = "Bài này cứ bị ngắt giữa chừng";
                } else if (!AudioErrorText.isWorthWaiting(lastAudioErrorDetail) && rebuildPlayerAndContinue()) {
                    return;
                }
                // Chỉ rớt mạng thì link nhạc vẫn còn dùng được, giữ lại để nối lại cho nhanh.
                if (ytResolver != null && !AudioErrorText.isNetworkProblem(lastAudioErrorDetail)) {
                    ytResolver.invalidateCachedStream(activeWebVideoId);
                }
                onTrackAudioUnavailable(requestSeq, lastAudioErrorDetail);
            }
        };
        mainHandler.post(playbackGuardTick);
    }

    /** Máy chủ nhạc có trả lời nhưng không cho tải tiếp, hoặc gửi về thứ không phải nhạc. */
    private static boolean isStreamRefused(PlaybackException error) {
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED:
                return true;
            default:
                for (Throwable t = error.getCause(); t != null; t = t.getCause()) {
                    if (t instanceof HttpDataSource.InvalidResponseCodeException) return true;
                }
                return false;
        }
    }

    /**
     * Luồng đang phát không dùng được nữa (link hết hạn, điện thoại đổi địa chỉ mạng, YouTube siết một cách lấy nhạc):
     * lấy luồng mới bằng cách khác rồi phát tiếp từ đúng chỗ đang nghe.
     *
     * @return false nếu bài này đã phải đổi quá nhiều lần
     */
    private boolean switchStreamAndContinue() {
        final String vid = YouTubeResolver.extractVideoId(activeWebVideoId);
        if (vid == null || ytResolver == null || ++streamSwitches > MAX_STREAM_SWITCHES) return false;
        NetTrace.add("Đổi luồng nhạc lần " + streamSwitches + " vì " + lastAudioErrorDetail);
        ytResolver.markStreamRejected(vid, currentStreamResult);
        rememberCurrentTrack(vid);
        playPendingTrack(requestSeq);
        return true;
    }

    /**
     * Bộ giải mã hoặc đường ra loa hỏng giữa chừng (vừa đổi Bluetooth, app khác chiếm loa): dựng lại trình phát rồi phát
     * tiếp từ chỗ đang nghe. Mỗi bài chỉ làm một lần.
     */
    private boolean rebuildPlayerAndContinue() {
        final YouTubeResolver.StreamResult stream = currentStreamResult;
        if (playerRebuiltForTrack || stream == null || player == null) return false;
        playerRebuiltForTrack = true;
        NetTrace.add("Dựng lại trình phát vì " + lastAudioErrorDetail);
        final int seq = requestSeq;
        final long stoppedAtMs = Math.max(0L, player.getCurrentPosition());
        final String title = currentTrackTitle;
        final String author = currentTrackSub;
        setLoadingState("Đang phát lại: " + title);
        mainHandler.post(() -> {
            if (seq != requestSeq || isFinishing()) return;
            rebuildExoPlayerForTier(COMPAT_TIER_DEFAULT, false);
            playResolvedStream(stream, title, author, stoppedAtMs);
        });
        return true;
    }

    /** Tạo ExoPlayer trong lúc chờ mạng trả link bài đầu tiên, để không cộng thêm thời gian chờ. */
    private void warmUpPlayer() {
        if (player != null) return;
        mainHandler.post(() -> {
            if (player == null && !isFinishing()) rebuildExoPlayerForTier(COMPAT_TIER_DEFAULT, false);
        });
    }

    private void inflateVideoViews() {
        if (playerView == null) playerView = inflatePlayerView(R.id.stubPlayerView);
        if (playerViewTexture == null) playerViewTexture = inflatePlayerView(R.id.stubPlayerViewTexture);
    }

    private PlayerView inflatePlayerView(int stubId) {
        View stub = findViewById(stubId);
        return stub instanceof ViewStub ? (PlayerView) ((ViewStub) stub).inflate() : null;
    }

    private void rebuildExoPlayerForTier(int tier, boolean showVideoSurface) {
        int normalizedTier = tier >= COMPAT_TIER_SW_TEXTURE ? COMPAT_TIER_SW_TEXTURE
                : (tier == COMPAT_TIER_SW_SURFACE ? COMPAT_TIER_SW_SURFACE : COMPAT_TIER_DEFAULT);
        boolean effectiveShowSurface = showVideoSurface && playingLocalPlaylist && !compatAudioOnlyActive;
        if (playerView != null) {
            playerView.hideController();
            playerView.setPlayer(null);
            playerView.setVisibility(View.GONE);
        }
        if (playerViewTexture != null) {
            playerViewTexture.hideController();
            playerViewTexture.setPlayer(null);
            playerViewTexture.setVisibility(View.GONE);
        }
        if (player != null) {
            if (exoPlayerListener != null) {
                player.removeListener(exoPlayerListener);
            }
            player.release();
            player = null;
        }

        // Tuned strictly for 1GB RAM Android 4.x head units: 6MB buffer cap + fast audio start (450ms).
        // Nhạc AAC chỉ khoảng 1 MB mỗi phút nên giữ sẵn 2-3 phút: qua hầm hay đoạn đèo mất sóng vẫn nghe liền.
        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setAllocator(new DefaultAllocator(true, 16 * 1024))
                .setBufferDurationsMs(120_000, 180_000, 450, 1000)
                .setTargetBufferBytes(6 * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build();
        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(this)
                .setEnableDecoderFallback(true);
        if (normalizedTier >= COMPAT_TIER_SW_SURFACE) {
            renderersFactory.forceDisableMediaCodecAsynchronousQueueing();
            renderersFactory.setMediaCodecSelector(SOFTWARE_FIRST_CODEC_SELECTOR);
        }

        player = new ExoPlayer.Builder(this, renderersFactory)
                .setLoadControl(loadControl)
                .setSeekBackIncrementMs(10000L)
                .setSeekForwardIncrementMs(10000L)
                .build();
        playerBuiltTier = normalizedTier;
        // Không tự dừng nhạc app khi giọng chỉ đường Maps hoặc thông báo Bluetooth phát lên
        player.setWakeMode(C.WAKE_MODE_NETWORK);
        player.setAudioAttributes(
                new AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                false
        );
        if (exoPlayerListener != null) {
            player.addListener(exoPlayerListener);
        }

        boolean useTex = normalizedTier >= COMPAT_TIER_SW_TEXTURE && playerViewTexture != null;
        PlayerView activePv = useTex ? playerViewTexture : playerView;
        PlayerView inactivePv = useTex ? playerView : playerViewTexture;
        if (inactivePv != null) {
            inactivePv.hideController();
            inactivePv.setVisibility(View.GONE);
        }
        if (activePv != null) {
            activePv.setVisibility(effectiveShowSurface ? View.VISIBLE : View.GONE);
            if (!effectiveShowSurface) {
                activePv.hideController();
                player.clearVideoSurface();
            }
            bindPlayerViewControls(activePv);
            activePv.setPlayer(player);
        }
        applyExoQualityAndSpeed();
    }

    private void ensurePlayerMatchesTier(int tier, boolean showVideoSurface) {
        int needed = tier >= COMPAT_TIER_SW_TEXTURE ? COMPAT_TIER_SW_TEXTURE
                : (tier == COMPAT_TIER_SW_SURFACE ? COMPAT_TIER_SW_SURFACE : COMPAT_TIER_DEFAULT);
        boolean effectiveShowSurface = showVideoSurface && playingLocalPlaylist && !compatAudioOnlyActive;
        if (player == null || playerBuiltTier != needed) {
            rebuildExoPlayerForTier(needed, effectiveShowSurface);
        } else {
            boolean useTex = needed >= COMPAT_TIER_SW_TEXTURE && playerViewTexture != null;
            PlayerView activePv = useTex ? playerViewTexture : playerView;
            PlayerView inactivePv = useTex ? playerView : playerViewTexture;
            if (inactivePv != null) {
                inactivePv.hideController();
                inactivePv.setPlayer(null);
                inactivePv.setVisibility(View.GONE);
            }
            if (activePv != null) {
                activePv.setVisibility(effectiveShowSurface ? View.VISIBLE : View.GONE);
                if (!effectiveShowSurface) {
                    activePv.hideController();
                    if (player != null) player.clearVideoSurface();
                }
                bindPlayerViewControls(activePv);
                if (activePv.getPlayer() != player) {
                    activePv.setPlayer(player);
                }
            }
        }
    }

    private void hideAllYouTubeVideoSurfaces() {
        if (player != null && (!playingLocalPlaylist || compatAudioOnlyActive || preferredAudioOnly)) {
            try {
                player.clearVideoSurface();
            } catch (Throwable ignored) {
            }
        }
        if (!playingLocalPlaylist || compatAudioOnlyActive || preferredAudioOnly) {
            if (playerView != null) {
                playerView.hideController();
                playerView.setVisibility(View.GONE);
            }
            if (playerViewTexture != null) {
                playerViewTexture.hideController();
                playerViewTexture.setVisibility(View.GONE);
            }
        }
        if (webFullscreenContainer != null && webFullscreenContainer.getVisibility() != View.GONE) {
            webFullscreenContainer.setVisibility(View.GONE);
        }
        shutdownYouTubeWebView();
    }

    private void cancelScheduledNextTrackPrewarm() {
        if (pendingNextTrackPrewarm != null) {
            mainHandler.removeCallbacks(pendingNextTrackPrewarm);
            pendingNextTrackPrewarm = null;
        }
    }

    private void scheduleNextTrackPrewarm() {
        cancelScheduledNextTrackPrewarm();
        if (playingLocalPlaylist || ytResolver == null || currentResults.isEmpty()) return;
        final String curVid = activeWebVideoId;
        final int expectedSeq = requestSeq;
        pendingNextTrackPrewarm = () -> {
            pendingNextTrackPrewarm = null;
            if (isFinishing() || expectedSeq != requestSeq || playingLocalPlaylist) return;
            // Bài được chọn "phát tiếp theo" chỉ nạp sẵn ở đây; hết bài hiện tại mới chuyển sang.
            String nextVid = queuedNextVideoId;
            if (nextVid == null || nextVid.isEmpty()) {
                int next = chooseNextIndex(curVid);
                nextVid = next >= 0 ? currentResults.get(next).videoId : "";
                plannedNextVideoId = nextVid;
            }
            if (!nextVid.isEmpty()) ytResolver.preloadStreamAsync(nextVid);
        };
        mainHandler.postDelayed(pendingNextTrackPrewarm, 1200L);
    }

    private void bindPlayerViewControls(PlayerView pv) {
        if (pv == null) return;
        pv.setControllerShowTimeoutMs(3000);
        pv.setControllerAutoShow(!webEngineActive && currentStreamResult != null);
        pv.setResizeMode(ASPECT_MODES[resizeModeIndex]);
        pv.hideController();

        btnYtPrev = pv.findViewById(R.id.btnYtPrev);
        btnYtNext = pv.findViewById(R.id.btnYtNext);
        btnYtOverlaySettings = pv.findViewById(R.id.btnYtOverlaySettings);
        txtYtOverlayMeta = pv.findViewById(R.id.txtYtOverlayMeta);
        if (btnYtPrev != null) {
            btnYtPrev.setOnClickListener(v -> handleRemoteAction("prev"));
        }
        if (btnYtNext != null) {
            btnYtNext.setOnClickListener(v -> handleRemoteAction("next"));
        }
        if (btnYtOverlaySettings != null) {
            btnYtOverlaySettings.setOnClickListener(v -> showYouTubeSettingsMenu());
        }
        if (exoDoubleTapDetector != null) {
            pv.setOnTouchListener((v, ev) -> {
                exoDoubleTapDetector.onTouchEvent(ev);
                return false;
            });
        }
    }

    private static boolean isDecoderOrRenderFailure(PlaybackException error) {
        if (error == null) return false;
        int code = error.errorCode;
        if (code == PlaybackException.ERROR_CODE_DECODING_FAILED
                || code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                || code == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED
                || code == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
                || code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                || code == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
                || code == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED) {
            return true;
        }
        Throwable cause = error.getCause();
        return (cause instanceof MediaCodecDecoderException)
                || (cause instanceof MediaCodecRenderer.DecoderInitializationException);
    }

    private boolean tryRecoverFromDecodingError(PlaybackException error) {
        if (!playingLocalPlaylist || compatAudioOnlyActive || preferredAudioOnly || currentStreamResult == null) {
            return false;
        }
        long resumeMs = player != null ? Math.max(0L, player.getCurrentPosition()) : 0L;
        int nextTier = activeCompatTier + 1;

        if (nextTier == COMPAT_TIER_HLS_TEXTURE
                && (currentStreamResult.isHls
                || currentStreamResult.hlsFallbackUrl == null
                || currentStreamResult.hlsFallbackUrl.isEmpty())) {
            nextTier++;
        }
        if (nextTier > COMPAT_TIER_AUDIO_OR_WEB) {
            return false;
        }

        if (nextTier == COMPAT_TIER_SW_SURFACE || nextTier == COMPAT_TIER_SW_TEXTURE) {
            activeCompatTier = nextTier;
            compatAudioOnlyActive = false;
            YouTubeResolver.QualityOption safeOpt = currentStreamResult.findBestForMaxHeight(360);
            String vUrl = safeOpt != null ? safeOpt.videoUrl
                    : (!currentActiveVideoUrl.isEmpty() ? currentActiveVideoUrl : currentStreamResult.videoUrl);
            currentActiveVideoUrl = vUrl != null ? vUrl : "";
            currentActiveQualityLabel = safeOpt != null ? safeOpt.label : currentActiveQualityLabel;
            setLoadingState(nextTier == COMPAT_TIER_SW_SURFACE
                    ? "Đang chuyển giải mã phần mềm..."
                    : "Đang chuyển TextureView tương thích...");
            ensurePlayerMatchesTier(activeCompatTier, true);
            MediaSource source = buildMediaSource(currentActiveVideoUrl, currentStreamResult.audioUrl, currentStreamResult.isHls);
            applyExoQualityAndSpeed();
            updateAdjustmentButtonsUi();
            player.setMediaSource(source);
            if (resumeMs > 0L) player.seekTo(resumeMs);
            player.prepare();
            player.play();
            return true;
        }

        if (nextTier == COMPAT_TIER_HLS_TEXTURE) {
            activeCompatTier = COMPAT_TIER_HLS_TEXTURE;
            compatAudioOnlyActive = false;
            currentActiveVideoUrl = currentStreamResult.hlsFallbackUrl;
            currentActiveQualityLabel = "HLS";
            setLoadingState("Đang chuyển luồng HLS tương thích...");
            ensurePlayerMatchesTier(COMPAT_TIER_SW_TEXTURE, true);
            MediaSource source = buildMediaSource(currentStreamResult.hlsFallbackUrl, null, true);
            applyExoQualityAndSpeed();
            updateAdjustmentButtonsUi();
            player.setMediaSource(source);
            if (resumeMs > 0L) player.seekTo(resumeMs);
            player.prepare();
            player.play();
            return true;
        }

        if (nextTier == COMPAT_TIER_AUDIO_OR_WEB) {
            activeCompatTier = COMPAT_TIER_AUDIO_OR_WEB;
            boolean hasSepAudio = currentStreamResult.audioUrl != null && !currentStreamResult.audioUrl.isEmpty();
            String audioOrFallback = hasSepAudio ? currentStreamResult.audioUrl : currentActiveVideoUrl;
            if (audioOrFallback != null && !audioOrFallback.isEmpty()) {
                compatAudioOnlyActive = true;
                saveAudioOnlyPreference(true);
                currentActiveQualityLabel = "Audio";
                setLoadingState("Màn xe không giải mã hình — đang phát Chỉ Nhạc...");
                Toast.makeText(this, "Chuyển sang Chỉ phát nhạc (Audio-Only) ổn định trên đầu xe", Toast.LENGTH_LONG).show();
                ensurePlayerMatchesTier(COMPAT_TIER_SW_TEXTURE, false);
                if (playerView != null) playerView.setVisibility(View.GONE);
                if (playerViewTexture != null) playerViewTexture.setVisibility(View.GONE);
                MediaSource source = buildMediaSource(audioOrFallback, null, !hasSepAudio && currentStreamResult.isHls);
                applyExoQualityAndSpeed();
                updateAdjustmentButtonsUi();
                updateAudioStageUi();
                player.setMediaSource(source);
                if (resumeMs > 0L) player.seekTo(resumeMs);
                player.prepare();
                player.play();
                updateMediaSessionState();
                return true;
            }
        }
        return false;
    }

    private void saveAudioOnlyPreference(boolean enabled) {
        // Strictly Audio-Only across head unit builds to avoid video decoder failures.
        preferredAudioOnly = true;
        compatAudioOnlyActive = true;
        preferWebYouTube = false;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUDIO_ONLY_MODE, true)
                .apply();
    }

    private void saveCompatDecoderTier(int tier) {
        preferredCompatTier = Math.max(COMPAT_TIER_DEFAULT, Math.min(COMPAT_TIER_SW_TEXTURE, tier));
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_COMPAT_DECODER_TIER, preferredCompatTier)
                .apply();
    }

    private String getCompatTierLabel(int tier) {
        if (tier == COMPAT_TIER_SW_SURFACE) return "Phần mềm CPU (SW)";
        if (tier >= COMPAT_TIER_SW_TEXTURE) return "Phần mềm + TextureView";
        return "Tự động (Mặc định)";
    }

    private void showSeekBadge(String text) {
        if (txtSeekBadge == null) return;
        txtSeekBadge.setText(text);
        txtSeekBadge.setVisibility(View.VISIBLE);
        mainHandler.removeCallbacks(hideSeekBadgeTask);
        mainHandler.postDelayed(hideSeekBadgeTask, 700L);
    }

    private final Runnable hideSeekBadgeTask = () -> {
        if (txtSeekBadge != null) {
            txtSeekBadge.setVisibility(View.GONE);
        }
    };

    private void setupWebYouTubePlayer() {
        if (youtubeWebView == null) {
            return;
        }
        WebSettings ws = youtubeWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);
        youtubeWebView.addJavascriptInterface(new AndroidYtBridge(), "AndroidYtBridge");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            ws.setMediaPlaybackRequiresUserGesture(false);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        youtubeWebView.setBackgroundColor(Color.BLACK);
        youtubeWebView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                super.onProgressChanged(view, newProgress);
                if (newProgress >= 35 && webEngineActive && webFallbackMobileMode) {
                    String u = view.getUrl();
                    if (u != null && u.contains("m.youtube.com/watch")) {
                        injectMobileTheaterHook();
                    }
                }
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (webAudioOnlyMode) {
                    if (callback != null) callback.onCustomViewHidden();
                    return;
                }
                if (webCustomView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                webCustomView = view;
                webCustomCallback = callback;
                webFullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                webFullscreenContainer.setVisibility(View.VISIBLE);
                enableImmersiveMode();
            }

            @Override
            public void onHideCustomView() {
                if (webCustomView == null) return;
                webFullscreenContainer.removeView(webCustomView);
                webFullscreenContainer.setVisibility(View.GONE);
                webCustomView = null;
                if (webCustomCallback != null) {
                    webCustomCallback.onCustomViewHidden();
                    webCustomCallback = null;
                }
                enableImmersiveMode();
            }
        });
        youtubeWebView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return shouldBlockNavigation(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && request != null && request.getUrl() != null) {
                    return shouldBlockNavigation(request.getUrl().toString());
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (!webEngineActive) return;
                if (url != null && url.contains("/yt-embed")) {
                    webEmbedLoaded = true;
                    evalWebJs("ytSetRate(" + SPEED_VALUES[speedIndex] + ");");
                } else if (webFallbackMobileMode && url != null && url.contains("m.youtube.com/watch")) {
                    injectMobileTheaterHook();
                }
            }
        });
    }

    private boolean shouldBlockNavigation(String url) {
        if (url == null) return true;
        return !(url.startsWith("http://localhost")
                || url.startsWith("https://www.youtube.com")
                || url.startsWith("https://m.youtube.com")
                || url.startsWith("https://music.youtube.com")
                || url.startsWith("https://consent.youtube.com")
                || url.startsWith("https://youtu.be")
                || url.startsWith("https://www.youtube-nocookie.com"));
    }

    private void injectMobileTheaterHook() {
        String js = "(function(){"
                + "if(window.__carYtHook)return;window.__carYtHook=true;"
                + "window.__carUserPaused=false;"
                + "window.__carTargetVolume=" + getCurrentMixedVolume() + ";"
                + "var st=document.createElement('style');"
                + "st.innerHTML='body{background:#000!important;overflow:hidden!important;}ytm-mobile-topbar-renderer,.ytm-autonav-bar,ytm-comments-entry-point-header-renderer,ytm-watch-flexy,#player-container-id,.player-container,a{display:none!important;visibility:hidden!important;}video{width:1px!important;height:1px!important;opacity:0!important;position:fixed!important;left:-9999px!important;top:-9999px!important;pointer-events:none!important;}';"
                + "document.head.appendChild(st);"
                + "setInterval(function(){"
                + "  var skipBtn=document.querySelector('.ytp-ad-skip-button,.ytp-skip-ad-button,.ytp-ad-skip-button-modern');"
                + "  if(skipBtn){try{skipBtn.click();}catch(e){}}"
                + "  var btns=document.querySelectorAll('.ytp-unmute,button,[role=\"button\"]');"
                + "  for(var bi=0;bi<btns.length;bi++){"
                + "    var b=btns[bi];if(!b||b.offsetParent===null)continue;"
                + "    var lbl=((b.getAttribute('aria-label')||'')+' '+(b.innerText||b.textContent||'')).toLowerCase();"
                + "    if(b.classList.contains('ytp-unmute')||lbl.indexOf('unmute')>=0||lbl.indexOf('bật tiếng')>=0"
                + "       ||lbl.indexOf('accept all')>=0||lbl.indexOf('chấp nhận tất cả')>=0||lbl.indexOf('tôi đồng ý')>=0){"
                + "      try{b.click();}catch(e){}"
                + "    }"
                + "  }"
                + "  var v=document.querySelector('video');"
                + "  if(!v)return;"
                + "  if(!v.__carBound){v.__carBound=true;v.__carEndedSent=false;v.__carStarted=false;v.__carLastTime=-1;v.__carPlayTries=0;v.__carStallTicks=0;"
                + "    v.playbackRate=" + SPEED_VALUES[speedIndex] + ";"
                + "    try{v.muted=false;v.volume=(window.__carTargetVolume!=null?window.__carTargetVolume:1.0);}catch(e){}"
                + "    v.play().catch(function(){});"
                + "    v.addEventListener('ended',function(){if(v.__carEndedSent)return;v.__carEndedSent=true;try{window.AndroidYtBridge.onYtState(0,Math.round((v.currentTime||0)*1000),Math.round((v.duration||0)*1000),document.title);}catch(e){}});"
                + "  }"
                + "  if(!window.__carUserPaused){"
                + "    if(v.muted){try{v.muted=false;}catch(e){}}"
                + "    var tv=(window.__carTargetVolume!=null?window.__carTargetVolume:1.0);"
                + "    if(Math.abs((v.volume||0)-tv)>0.02){try{v.volume=tv;}catch(e){}}"
                + "    if(v.paused&&!v.ended){"
                + "      v.__carPlayTries=(v.__carPlayTries||0)+1;"
                + "      v.play().catch(function(){if(v.__carPlayTries>=2){try{window.AndroidYtBridge.onYtNeedsGesture();}catch(e){}}});"
                + "      if(v.readyState>=1&&(v.__carPlayTries===1||(v.__carPlayTries%3)===0)){"
                + "        var pb=document.querySelector('button.ytp-large-play-button,button[aria-label*=\"Play\"],button[aria-label*=\"Phát\"],.player-control-play-pause-icon');"
                + "        if(pb){try{pb.click();}catch(e){}}"
                + "        if(v.__carPlayTries===3){try{window.AndroidYtBridge.onYtNeedsGesture();}catch(e){}}"
                + "      }"
                + "    }"
                + "  }"
                + "  var ct=v.currentTime||0;"
                + "  var advanced=(ct>0.15&&ct>v.__carLastTime+0.02);"
                + "  if(advanced){v.__carStarted=true;v.__carStallTicks=0;}else if(!v.paused){v.__carStallTicks=(v.__carStallTicks||0)+1;}"
                + "  v.__carLastTime=ct;"
                + "  var adPlaying=!!document.querySelector('.ad-showing,.ad-interrupting');"
                + "  var trulyPlaying=(!adPlaying&&!v.ended&&!v.paused&&v.readyState>=2&&(v.__carStarted||ct>0.15)&&v.__carStallTicks<3);"
                + "  var code=adPlaying?3:(v.ended?0:(v.paused?2:(trulyPlaying?1:3)));"
                + "  var curMs=adPlaying?0:Math.round(ct*1000);"
                + "  var durMs=adPlaying?0:Math.round((v.duration||0)*1000);"
                + "  try{window.AndroidYtBridge.onYtState(code,curMs,durMs,document.title);}catch(e){}"
                + "},800);"
                + "})();";
        evalWebJs(js);
    }

    private void evalWebJs(String script) {
        if (youtubeWebView == null || !webEngineActive) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            youtubeWebView.evaluateJavascript(script, null);
        } else {
            youtubeWebView.loadUrl("javascript:" + script);
        }
    }

    private final class AndroidYtBridge {
        @JavascriptInterface
        public void onYtReady(final String title, final long durationMs) {
            mainHandler.post(() -> {
                if (!webEngineActive) return;
                progressVideo.setVisibility(View.GONE);
                dotVideo.setBackgroundResource(R.drawable.bg_dot_green);
                layoutIdleWelcome.setVisibility(View.GONE);
                if (durationMs > 0) webDurationMs = durationMs;
                if (title != null && !title.isEmpty() && currentTrackTitle.startsWith("YouTube Video")) {
                    currentTrackTitle = title;
                    txtVideoStatus.setText(title);
                }
                evalWebJs("ytSetRate(" + SPEED_VALUES[speedIndex] + ");");
                updateNowPlayingUi();
            });
        }

        @JavascriptInterface
        public void onYtState(final int state, final long curMs, final long durMs, final String title) {
            mainHandler.post(() -> {
                if (!webEngineActive) return;
                webPositionMs = Math.max(0L, curMs);
                if (durMs > 0) webDurationMs = durMs;
                if (title != null && !title.isEmpty()
                        && (currentTrackTitle.startsWith("YouTube") || currentTrackTitle.startsWith("Đang tải"))) {
                    String cleanTitle = title.replace(" - YouTube", "").trim();
                    if (!cleanTitle.isEmpty()) {
                        currentTrackTitle = cleanTitle;
                    }
                }
                if (state == 1) { // PLAYING
                    webIsPlaying = true;
                    progressVideo.setVisibility(View.GONE);
                    dotVideo.setBackgroundResource(R.drawable.bg_dot_green);
                    layoutIdleWelcome.setVisibility(View.GONE);
                    updateYouTubeTopBarReturnHomeUi();
                    txtVideoStatus.setText(webAudioOnlyMode ? ("[Audio] " + currentTrackTitle) : currentTrackTitle);
                    updateAudioStageUi();
                    updateMediaSessionState();
                } else if (state == 2) { // PAUSED
                    webIsPlaying = false;
                    progressVideo.setVisibility(View.GONE);
                    dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
                    updateAudioStageUi();
                    updateMediaSessionState();
                } else if (state == 3) { // BUFFERING
                    progressVideo.setVisibility(View.VISIBLE);
                    dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
                } else if (state == 0) { // ENDED
                    webIsPlaying = false;
                    progressVideo.setVisibility(View.GONE);
                    playNextTrackOrRandomRelated(false, requestSeq);
                    updateMediaSessionState();
                }
                updateNowPlayingUi();
            });
        }

        @JavascriptInterface
        public void onYtRate(final String rateStr) {
            mainHandler.post(() -> {
                try {
                    float r = Float.parseFloat(rateStr);
                    for (int i = 0; i < SPEED_VALUES.length; i++) {
                        if (Math.abs(SPEED_VALUES[i] - r) < 0.05f) {
                            speedIndex = i;
                            updateAdjustmentButtonsUi();
                            break;
                        }
                    }
                } catch (Exception ignored) {
                }
            });
        }

        @JavascriptInterface
        public void onYtNeedsGesture() {
            mainHandler.post(() -> {
                if (!webEngineActive || !webAudioOnlyMode || webGestureAttempted || youtubeWebView == null) return;
                webGestureAttempted = true;
                int w = youtubeWebView.getWidth();
                int h = youtubeWebView.getHeight();
                if (w > 20 && h > 20) {
                    long downTime = android.os.SystemClock.uptimeMillis();
                    float x = w * 0.5f;
                    float y = h * 0.28f;
                    MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0);
                    MotionEvent up = MotionEvent.obtain(downTime, downTime + 40L, MotionEvent.ACTION_UP, x, y, 0);
                    youtubeWebView.dispatchTouchEvent(down);
                    youtubeWebView.dispatchTouchEvent(up);
                    down.recycle();
                    up.recycle();
                }
            });
        }

        @JavascriptInterface
        public void onYtError(final int code) {
            mainHandler.post(() -> {
                if (!webEngineActive) return;
                if (!webFallbackMobileMode && (code == 101 || code == 150 || code == 152 || code == 153 || code == 5)) {
                    webFallbackMobileMode = true;
                    webEmbedLoaded = false;
                    setLoadingState("Đang chuyển sang YouTube Mobile...");
                    if (youtubeWebView != null) {
                        youtubeWebView.loadUrl("https://m.youtube.com/watch?v=" + activeWebVideoId);
                    }
                    return;
                }
                progressVideo.setVisibility(View.GONE);
                dotVideo.setBackgroundResource(R.drawable.bg_dot_red);
                if (currentPlayIndex >= 0 && currentPlayIndex + 1 < currentResults.size() && currentPlayIndex + 1 < 5) {
                    tryPlayListFromIndex(currentResults, currentPlayIndex + 1, requestSeq);
                } else {
                    setErrorState("Video bị hạn chế nhúng (" + code + ")");
                }
            });
        }
    }

    private int getEffectiveMaxResolveHeight() {
        if (preferredQualityHeight > 0) {
            if (activeCompatTier >= COMPAT_TIER_SW_SURFACE && preferredQualityHeight > 360) {
                return 360;
            }
            return preferredQualityHeight;
        }
        if (activeCompatTier >= COMPAT_TIER_SW_SURFACE) {
            return 360;
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP ? 720 : 480;
    }

    private void applyExoQualityAndSpeed() {
        if (player == null) return;
        int h = getEffectiveMaxResolveHeight();
        int w = h >= 1080 ? 1920 : (h >= 720 ? 1280 : (h >= 480 ? 854 : 640));
        int maxBr = h >= 1080 ? 6_000_000 : (h >= 720 ? 3_000_000 : 1_400_000);
        player.setTrackSelectionParameters(
                player.getTrackSelectionParameters()
                        .buildUpon()
                        .setMaxVideoSize(w, h)
                        .setMaxVideoBitrate(maxBr)
                        .setPreferredVideoMimeType(MimeTypes.VIDEO_H264)
                        .setPreferredAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, compatAudioOnlyActive || preferredAudioOnly || !playingLocalPlaylist)
                        .build()
        );
        player.setPlaybackSpeed(SPEED_VALUES[speedIndex]);
    }

    private void updateAdjustmentButtonsUi() {
        String qLabel = (playingLocalPlaylist && !compatAudioOnlyActive) ? "Video" : "Audio";
        if (btnQuality != null) {
            btnQuality.setVisibility(View.GONE);
            btnQuality.setClickable(false);
            btnQuality.setFocusable(false);
        }
        if (btnAspect != null) {
            btnAspect.setVisibility(View.GONE);
        }
        if (btnPlayerMode != null) {
            btnPlayerMode.setVisibility(View.GONE);
        }
        if (btnSortMode != null) {
            btnSortMode.setVisibility(View.GONE);
        }
        if (btnAudioTryVideo != null) {
            btnAudioTryVideo.setVisibility(View.GONE);
        }
        if (btnYtOverlaySettings != null) {
            btnYtOverlaySettings.setText("⚙ " + qLabel);
        }
        if (txtYtOverlayMeta != null) {
            txtYtOverlayMeta.setText(qLabel);
        }
    }

    private final YouTubeCardAdapter.Listener sharedYtCardListener = new YouTubeCardAdapter.Listener() {
        @Override
        public void onCardClicked(YouTubeResolver.SearchItem item, int position) {
            if (item == null) return;
            String pub = item.publishedText != null ? item.publishedText : "";
            if (pub.startsWith(YouTubeCardAdapter.CHANNEL_CARD_PREFIX)) {
                openYouTubeChannel(item.channelId, item.author);
                return;
            }
            if (pub.startsWith("VIDEO") || pub.startsWith("NHẠC")) {
                if (layoutSearchResults != null) layoutSearchResults.setVisibility(View.GONE);
                playLocalItemByUriOrTitle(item);
                return;
            }
            String vid = YouTubeResolver.extractVideoId(item.videoId);
            if (vid == null || vid.isEmpty()) {
                setSearchInputSilently(item.title);
                handleSearchOrPlay();
                return;
            }
            boolean fromSearchOverlay = layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE;
            cameFromSearchResults = fromSearchOverlay;
            if (fromSearchOverlay) {
                layoutSearchResults.setVisibility(View.GONE);
                if (activeSearchPanelTab == HISTORY_TAB_RESULTS) {
                    int realIdx = currentResults.indexOf(item);
                    if (realIdx < 0) realIdx = position;
                    currentPlayIndex = realIdx;
                    preferRelatedRadioNext = true;
                    resolveAndPlay(item.videoId, item.title, item.author, realIdx);
                    return;
                }
            } else {
                syncPlaybackQueueFromList(welcomeFeedItems, position);
            }
            preferRelatedRadioNext = !fromSearchOverlay && activeYtNavTab == YT_NAV_HOME;
            resolveAndPlay(item.videoId, item.title, item.author, currentPlayIndex);
        }

        @Override
        public void onFavoriteToggled(YouTubeResolver.SearchItem item) {
            if (ytLibrary == null || item == null) return;
            boolean added = ytLibrary.toggleFavorite(item);
            if (added) {
                ytHomeFeedDirty = true;
                String ch = YouTubeLibraryStore.sanitizeChannelName(item.author);
                if (!ch.isEmpty()) {
                    ytLibrary.recordRecentChannel(item.channelId, ch, item.videoId);
                }
            }
            if (welcomeFeedAdapter != null) welcomeFeedAdapter.notifyDataSetChanged();
            if (searchAdapter != null) searchAdapter.notifyDataSetChanged();
            if (activeYtNavTab == YT_NAV_FAVORITES) {
                renderWelcomePlayedFeed();
            }
            updateAudioStageUi();
            Toast.makeText(MainActivity.this,
                    added ? "Đã thêm vào Video yêu thích" : "Đã bỏ khỏi Video yêu thích",
                    Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onOpenChannel(YouTubeResolver.SearchItem item) {
            if (item == null) return;
            openYouTubeChannel(item.channelId, item.author);
        }

        @Override
        public void onDownloadClicked(YouTubeResolver.SearchItem item) {
            downloadYouTubeItemToUsb(item);
        }

        @Override
        public void onMoreActions(YouTubeResolver.SearchItem item, int position) {
            showYouTubeCardActionsDialog(item);
        }

        @Override
        public boolean isFavorite(String videoId) {
            return ytLibrary != null && ytLibrary.isFavorite(videoId);
        }

        @Override
        public String getActiveVideoId() {
            return activeWebVideoId;
        }

        @Override
        public void bindThumbnail(String videoId, ImageView targetImg) {
            fetchYouTubeThumbAsync(videoId, targetImg, null);
        }
    };

    private final YouTubeCardAdapter.ExtraActionsListener sharedYtExtraListener =
            new YouTubeCardAdapter.ExtraActionsListener() {
        @Override
        public void onPlayNext(YouTubeResolver.SearchItem item, int position) {
            if (item == null) return;
            String pub = item.publishedText != null ? item.publishedText : "";
            if (pub.startsWith("VIDEO") || pub.startsWith("NHẠC")) {
                Toast.makeText(MainActivity.this, "Đã ưu tiên trong danh sách trên xe: " + item.title, Toast.LENGTH_SHORT).show();
                return;
            }
            String vid = YouTubeResolver.extractVideoId(item.videoId);
            if (vid == null || vid.isEmpty()) return;
            String activeVid = YouTubeResolver.extractVideoId(activeWebVideoId);
            if (vid.equals(activeVid)) {
                Toast.makeText(MainActivity.this, "Bài này đang phát", Toast.LENGTH_SHORT).show();
                return;
            }
            for (int i = currentResults.size() - 1; i >= 0; i--) {
                String existingVid = YouTubeResolver.extractVideoId(currentResults.get(i).videoId);
                if (vid.equals(existingVid)) {
                    currentResults.remove(i);
                    if (i < currentPlayIndex) {
                        currentPlayIndex--;
                    } else if (i == currentPlayIndex) {
                        currentPlayIndex = Math.min(currentPlayIndex, currentResults.size() - 1);
                    }
                }
            }
            int insertIdx = (currentPlayIndex >= 0 && currentPlayIndex < currentResults.size())
                    ? (currentPlayIndex + 1) : 0;
            currentResults.add(insertIdx, item);
            queuedNextVideoId = vid;
            preferRelatedRadioNext = false;
            if (ytResolver != null) {
                ytResolver.preloadStreamAsync(vid);
            }
            updateShowResultsButtonState();
            if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE
                    && activeSearchPanelTab == HISTORY_TAB_RESULTS) {
                refreshSearchPanelList();
            }
            Toast.makeText(MainActivity.this, "Sẽ phát tiếp theo: " + item.title, Toast.LENGTH_SHORT).show();
        }

        @Override
        public void onAddToPlaylist(YouTubeResolver.SearchItem item, int position) {
            showAddToPlaylistDialog(item);
        }

        @Override
        public int getActiveProgressPermille(String videoId) {
            String targetVid = YouTubeResolver.extractVideoId(videoId);
            String activeVid = YouTubeResolver.extractVideoId(activeWebVideoId);
            if (targetVid == null || activeVid == null || !targetVid.equals(activeVid)) {
                return 0;
            }
            long dur = getActiveDurationMs();
            if (dur <= 0L) return 0;
            long pos = getActivePositionMs();
            return (int) Math.max(0L, Math.min(1000L, (pos * 1000L) / dur));
        }

        @Override
        public void onSeekPermille(String videoId, int permille) {
            String targetVid = YouTubeResolver.extractVideoId(videoId);
            String activeVid = YouTubeResolver.extractVideoId(activeWebVideoId);
            if (targetVid == null || activeVid == null || !targetVid.equals(activeVid)) {
                return;
            }
            long dur = getActiveDurationMs();
            if (dur <= 0L) return;
            int clamped = Math.max(0, Math.min(1000, permille));
            long targetMs = (dur * clamped) / 1000L;
            seekActivePlaybackToMs(targetMs);
            updateVisibleYouTubeCardWaveformProgress(clamped);
            showSeekBadge("⏩ " + formatDurationMs(targetMs));
        }
    };

    private void setupSearchUi() {
        CockpitThemeEngine.ThemeSpec themeSpec = CockpitThemeEngine.getSpec(cockpitThemeId);
        searchAdapter = new YouTubeCardAdapter(this, visibleListItems, sharedYtCardListener);
        searchAdapter.setExtraActionsListener(sharedYtExtraListener);
        searchAdapter.setThemeSpec(themeSpec);
        if (gridSearchResults != null) {
            gridSearchResults.setAdapter(searchAdapter);
        }
        welcomeFeedAdapter = new YouTubeCardAdapter(this, welcomeFeedItems, sharedYtCardListener);
        welcomeFeedAdapter.setExtraActionsListener(sharedYtExtraListener);
        welcomeFeedAdapter.setThemeSpec(themeSpec);
        setupYouTubeNavRail();
        if (btnTabResults != null) {
            btnTabResults.setOnClickListener(v -> showYouTubeHistoryPanel(HISTORY_TAB_RESULTS));
        }
        if (btnTabPlayed != null) {
            btnTabPlayed.setOnClickListener(v -> showYouTubeHistoryPanel(HISTORY_TAB_PLAYED));
        }
        if (btnTabSearches != null) {
            btnTabSearches.setOnClickListener(v -> showYouTubeHistoryPanel(HISTORY_TAB_SEARCHES));
        }
        if (btnTabLocal != null) {
            btnTabLocal.setOnClickListener(v -> openLocalMediaBrowser());
        }
        if (btnClearHistory != null) {
            btnClearHistory.setOnClickListener(v -> clearActiveHistoryTab());
        }
        if (btnPlay != null) {
            btnPlay.setOnClickListener(v -> {
                if (isRouteExpanded && !dualAppMode) {
                    handleMapBarSearch();
                } else {
                    handleSearchOrPlay();
                }
            });
        }
        findViewById(R.id.btnClearSearch).setOnClickListener(v -> {
            setSearchInputSilently("");
            if (isRouteExpanded && !dualAppMode) {
                mapSearchDraft = "";
                if (layoutMapSearchResults != null) {
                    layoutMapSearchResults.setVisibility(View.GONE);
                }
            } else {
                ytSearchDraft = "";
                hideYtSuggestPanel();
            }
            edtVideoId.requestFocus();
        });
        setupMapBarSearchControls();
        setupYtSuggestControls();
        setupOneSideKeyboardControls();
        Button btnCloseSearchView = findViewById(R.id.btnCloseSearch);
        if (btnCloseSearchView != null) {
            btnCloseSearchView.setVisibility(View.VISIBLE);
            btnCloseSearchView.setText("Trang chủ");
            btnCloseSearchView.setOnClickListener(v -> returnToYouTubeHub(YT_NAV_HOME));
        }
        if (btnBackToAudioStage != null) {
            btnBackToAudioStage.setOnClickListener(v -> hideSearchPanelSafely());
        }
        btnShowResults.setOnClickListener(v -> toggleSearchResultsPanel());
        if (btnYtDownloadUsb != null) {
            btnYtDownloadUsb.setOnClickListener(v -> downloadActiveYouTubeTrackToUsb());
        }
        if (btnSortMode != null) {
            sortNewestFirst = false;
            btnSortMode.setVisibility(View.GONE);
            btnSortMode.setOnClickListener(null);
        }
        if (btnQuality != null) {
            btnQuality.setOnClickListener(null);
            btnQuality.setClickable(false);
            btnQuality.setFocusable(false);
        }
        if (btnAspect != null) {
            btnAspect.setVisibility(View.GONE);
            btnAspect.setOnClickListener(null);
        }
        if (btnPlayerMode != null) {
            btnPlayerMode.setVisibility(View.GONE);
            btnPlayerMode.setOnClickListener(null);
        }
        updateAdjustmentButtonsUi();
        loadYouTubeHistories();
        loadYouTubeHomeFeed(false);

        edtVideoId.setOnEditorActionListener((v, actionId, event) -> {
            if (!TypingDialog.isSubmit(actionId, event)) return false;
            submitSearchBox();
            return true;
        });
    }

    private void submitSearchBox() {
        if (isRouteExpanded && !dualAppMode) {
            handleMapBarSearch();
        } else {
            handleSearchOrPlay();
        }
    }

    private void setupOneSideKeyboardControls() {
        if (edtVideoId != null) {
            SystemKeyboardGuard.block(edtVideoId);
            edtVideoId.setOnTouchListener((v, event) -> {
                // Chạm lần đầu chỉ lấy tiêu điểm chứ không thành "click", nên bắt lúc nhấc tay.
                if (event.getActionMasked() == MotionEvent.ACTION_UP) v.post(this::onSearchBoxTapped);
                return false;
            });
        }
        if (btnKeyboardMode != null) {
            btnKeyboardMode.setOnClickListener(v -> {
                if (sideKeyboardVisible) {
                    hideOneSideKeyboard();
                } else {
                    showOneSideKeyboard();
                }
            });
            btnKeyboardMode.setOnLongClickListener(v -> {
                showKeyboardSideChooserDialog();
                return true;
            });
        }
    }

    private void onSearchBoxTapped() {
        if (isFinishing()) return;
        showOneSideKeyboard();
        if (!dualAppMode && (searchBarInMapMode || isRouteExpanded)) {
            prepareRouteSearch();
            if (edtVideoId.getText().toString().trim().isEmpty()) showRecentMapDestinationsIfAvailable();
        }
    }

    private void showKeyboardSideChooserDialog() {
        showDarkChoiceDialog(
                "Bàn phím nằm bên nào",
                new String[]{"Bên phải (khuyên dùng)", "Bên trái"},
                OneSideKeyboardHelper.savedSide(this) == OneSideKeyboardHelper.MODE_LEFT ? 1 : 0,
                idx -> {
                    OneSideKeyboardHelper.saveSide(this,
                            idx == 1 ? OneSideKeyboardHelper.MODE_LEFT : OneSideKeyboardHelper.MODE_RIGHT);
                    showOneSideKeyboard();
                });
    }

    private void updateKeyboardModeButtonUi() {
        if (btnKeyboardMode == null) return;
        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        btnKeyboardMode.setBackgroundDrawable(sideKeyboardVisible
                ? CockpitThemeEngine.makeOval(this, s.accent, s.accent, 0)
                : CockpitThemeEngine.makeOval(this, s.subCardBg, s.subCardPressed, s.subCardStroke));
        btnKeyboardMode.setImageDrawable(CarPlayIcons.createGlyph(
                this, CarPlayIcons.GLYPH_KEYBOARD, 20,
                sideKeyboardVisible ? s.accentInk : s.textPrimary));
    }

    private void showOneSideKeyboard() {
        if (edtVideoId == null) return;
        if (isShowingAppGrid) showAppGridPage(false);
        if (isShowingWallpaperPicker) showWallpaperPickerPage(false, false);
        if (isFullscreen) setFullscreen(false);

        edtVideoId.requestFocus();
        if (oneSideKeyboard == null) {
            oneSideKeyboard = new OneSideKeyboardHelper(this, new OneSideKeyboardHelper.HostCallback() {
                @Override
                public void onSubmit() {
                    submitSearchBox();
                }

                @Override
                public void onCloseRequested() {
                    hideOneSideKeyboard();
                }

                @Override
                public void onSwitchSide(int nextMode) {
                    OneSideKeyboardHelper.saveSide(MainActivity.this, nextMode);
                    showOneSideKeyboard();
                }
            });
        }

        int side = OneSideKeyboardHelper.savedSide(this);
        boolean left = side == OneSideKeyboardHelper.MODE_LEFT && kbLeftSlot != null;
        LinearLayout slot = left ? kbLeftSlot : kbRightSlot;
        LinearLayout otherSlot = left ? kbRightSlot : kbLeftSlot;
        if (slot == null) return;
        boolean mapMode = !dualAppMode && (isRouteExpanded || searchBarInMapMode);
        boolean alreadyThere = sideKeyboardVisible && slot.getVisibility() == View.VISIBLE;
        oneSideKeyboard.attach(slot, edtVideoId, side,
                mapMode ? OneSideKeyboardHelper.Purpose.MAP : OneSideKeyboardHelper.Purpose.MUSIC);
        if (alreadyThere) return; // chạm lại vào ô đang gõ: khỏi xếp lại cả màn hình

        sideKeyboardVisible = true;
        if (cardMap != null) cardMap.setVisibility(View.GONE);
        if (layoutRouteExpanded != null) layoutRouteExpanded.setVisibility(View.GONE);
        if (cardMedia != null) cardMedia.setVisibility(View.VISIBLE);
        if (layoutDashboard instanceof LinearLayout && cardMedia != null && spacerCards != null) {
            LinearLayout dash = (LinearLayout) layoutDashboard;
            int mediaIdx = dash.indexOfChild(cardMedia);
            int spacerIdx = dash.indexOfChild(spacerCards);
            if (spacerIdx != mediaIdx + 1) {
                dash.removeView(spacerCards);
                dash.addView(spacerCards, dash.indexOfChild(cardMedia) + 1);
            }
        }
        float density = getResources().getDisplayMetrics().density;
        int dashW = (layoutDashboard != null && layoutDashboard.getWidth() > 0)
                ? layoutDashboard.getWidth()
                : getResources().getDisplayMetrics().widthPixels;
        int contentWidthDp = Math.round(dashW / Math.max(1.0f, density));
        float kbRatio = OneSideKeyboardHelper.computeKeyboardPaneRatio(contentWidthDp);
        if (otherSlot != null) otherSlot.setVisibility(View.GONE);
        if (rightWidgetsColumn != null) rightWidgetsColumn.setVisibility(View.GONE);
        if (spacerCards != null) spacerCards.setVisibility(left ? View.GONE : View.VISIBLE);
        slot.setVisibility(View.VISIBLE);
        if (left) {
            SplitLayoutHelper.applyLinearWeights(slot, cardMedia, kbRatio);
        } else {
            SplitLayoutHelper.applyLinearWeights(cardMedia, slot, 1.0f - kbRatio);
        }
        updateKeyboardModeButtonUi();
        updateMediaBackButtonUi();
        updateYouTubeGridColumnsDeferred();
    }

    private void hideOneSideKeyboard() {
        if (oneSideKeyboard != null) {
            oneSideKeyboard.stopRepeatDelete();
        }
        if (!sideKeyboardVisible) return;
        sideKeyboardVisible = false;
        if (kbLeftSlot != null) kbLeftSlot.setVisibility(View.GONE);
        if (kbRightSlot != null) kbRightSlot.setVisibility(View.GONE);
        applyRightPanelVisibility(false);
        syncDashboardDualLayout(false);
        updateKeyboardModeButtonUi();
        updateMediaBackButtonUi();
        updateYouTubeGridColumnsDeferred();
        if ((dualAppMode || isRouteExpanded) && layoutRouteExpanded != null) {
            layoutRouteExpanded.post(this::updateAdaptiveMapHudLayout);
        }
    }

    private void syncSearchBarMode(boolean mapMode) {
        if (edtVideoId == null) return;
        if (dualAppMode) mapMode = false;
        if (mapMode == searchBarInMapMode) return;
        String currentText = edtVideoId.getText() != null ? edtVideoId.getText().toString() : "";
        if (mapMode) {
            ytSearchDraft = currentText;
            searchBarInMapMode = true;
            hideYtSuggestPanel();
            setSearchInputSilently(mapSearchDraft);
            edtVideoId.setHint("Tìm điểm đến trên bản đồ (gõ không dấu)...");
            if (btnPlay != null) {
                btnPlay.setText("Tìm đường");
                btnPlay.setTextColor(0xFFFFFFFF);
                btnPlay.setBackgroundResource(R.drawable.bg_carplay_btn_blue);
            }
            if (imgSearchGlyph != null) {
                imgSearchGlyph.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SEARCH, 16, 0xFF30D158));
            }
        } else {
            mapSearchDraft = currentText;
            searchBarInMapMode = false;
            if (pendingMapBarSuggest != null) {
                mainHandler.removeCallbacks(pendingMapBarSuggest);
            }
            if (layoutMapSearchResults != null) {
                layoutMapSearchResults.setVisibility(View.GONE);
            }
            setSearchInputSilently(ytSearchDraft);
            edtVideoId.setHint("Tìm bài hát, nghệ sĩ hoặc dán link...");
            if (btnPlay != null) {
                CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
                btnPlay.setText("Tìm");
                btnPlay.setTextColor(s.accentInk);
                btnPlay.setBackgroundDrawable(
                        CockpitThemeEngine.makeInteractiveRect(this, s.accent, s.accent, 0, 18));
            }
            if (imgSearchGlyph != null) {
                CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
                imgSearchGlyph.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SEARCH, 16, s.accent));
            }
        }
        if (oneSideKeyboard != null && sideKeyboardVisible) {
            oneSideKeyboard.setPurpose(
                    mapMode ? OneSideKeyboardHelper.Purpose.MAP : OneSideKeyboardHelper.Purpose.MUSIC);
        }
    }

    private void setupMapBarSearchControls() {
        View btnCloseMapSearch = findViewById(R.id.btnCloseMapSearch);
        if (btnCloseMapSearch != null) {
            btnCloseMapSearch.setOnClickListener(v -> {
                if (layoutMapSearchResults != null) {
                    layoutMapSearchResults.setVisibility(View.GONE);
                }
            });
        }
        if (listMapSearchResults != null) {
            mapBarSearchAdapter = new ArrayAdapter<RouteResolver.PlaceResult>(this, 0, mapBarSearchItems) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    LinearLayout row;
                    ImageView ivPin;
                    TextView tvName;
                    TextView tvSub;
                    TextView tvTag;
                    if (convertView instanceof LinearLayout && convertView.getTag() instanceof Object[]) {
                        row = (LinearLayout) convertView;
                        Object[] tags = (Object[]) convertView.getTag();
                        ivPin = (ImageView) tags[0];
                        tvName = (TextView) tags[1];
                        tvSub = (TextView) tags[2];
                        tvTag = (TextView) tags[3];
                    } else {
                        row = new LinearLayout(MainActivity.this);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setBackgroundResource(R.drawable.bg_list_row_selector);
                        row.setPadding(CarPlayIcons.dp(MainActivity.this, 8),
                                CarPlayIcons.dp(MainActivity.this, 7),
                                CarPlayIcons.dp(MainActivity.this, 8),
                                CarPlayIcons.dp(MainActivity.this, 7));

                        ivPin = new ImageView(MainActivity.this);
                        ivPin.setScaleType(ImageView.ScaleType.CENTER);
                        int box = CarPlayIcons.dp(MainActivity.this, 26);
                        row.addView(ivPin, new LinearLayout.LayoutParams(box, box));

                        LinearLayout col = new LinearLayout(MainActivity.this);
                        col.setOrientation(LinearLayout.VERTICAL);
                        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        colLp.leftMargin = CarPlayIcons.dp(MainActivity.this, 8);
                        colLp.rightMargin = CarPlayIcons.dp(MainActivity.this, 6);
                        col.setLayoutParams(colLp);

                        tvName = new TextView(MainActivity.this);
                        tvName.setTextSize(12.5f);
                        tvName.setTypeface(tvName.getTypeface(), android.graphics.Typeface.BOLD);
                        tvName.setSingleLine(true);
                        tvName.setEllipsize(android.text.TextUtils.TruncateAt.END);

                        tvSub = new TextView(MainActivity.this);
                        tvSub.setTextSize(10.5f);
                        tvSub.setSingleLine(true);
                        tvSub.setEllipsize(android.text.TextUtils.TruncateAt.END);

                        col.addView(tvName);
                        col.addView(tvSub);
                        row.addView(col);

                        tvTag = new TextView(MainActivity.this);
                        tvTag.setTextSize(10f);
                        tvTag.setTypeface(tvTag.getTypeface(), android.graphics.Typeface.BOLD);
                        tvTag.setSingleLine(true);
                        row.addView(tvTag);

                        row.setTag(new Object[]{ivPin, tvName, tvSub, tvTag});
                    }
                    CockpitThemeEngine.ThemeSpec ts = CockpitThemeEngine.getSpec(cockpitThemeId);
                    RouteResolver.PlaceResult p = getItem(position);
                    if (p != null) {
                        boolean isRecent = mapRecentKeys.contains(makePlaceKey(p));
                        GradientDrawable pinBg = new GradientDrawable();
                        pinBg.setShape(GradientDrawable.OVAL);
                        pinBg.setColor(isRecent ? 0x261A73E8 : 0x2CEB4335);
                        ivPin.setBackgroundDrawable(pinBg);
                        ivPin.setImageDrawable(GoogleMapIcons.createInlineDrawable(
                                MainActivity.this,
                                isRecent ? GoogleMapIcons.ICON_HISTORY_CLOCK : GoogleMapIcons.ICON_PIN_RED,
                                14,
                                isRecent ? 0xFF60A5FA : 0xFFEA4335));

                        tvName.setTextColor(ts.isLight ? 0xFF0F172A : 0xFFFFFFFF);
                        tvName.setText(p.name);

                        String sub = p.subtitle != null ? p.subtitle.trim() : "";
                        tvSub.setTextColor(ts.isLight ? 0xFF475569 : 0xFF98A2B3);
                        tvSub.setText(sub.isEmpty() ? "Địa điểm trên bản đồ" : sub);

                        String tagTxt = "";
                        if (hasLastGpsFix) {
                            tagTxt = "~" + RouteResolver.formatDistance(
                                    RouteResolver.distanceMeters(lastCarLat, lastCarLon, p.lat, p.lon));
                        } else if (isRecent) {
                            tagTxt = "Đã tìm";
                        }
                        tvTag.setText(tagTxt);
                        tvTag.setTextColor(isRecent ? 0xFF64D2FF : (ts.isLight ? 0xFF1D4ED8 : 0xFFAEAEB2));
                    }
                    return row;
                }
            };
            listMapSearchResults.setAdapter(mapBarSearchAdapter);
            listMapSearchResults.setOnItemClickListener((parent, view, position, id) -> {
                if (position < 0 || position >= mapBarSearchItems.size()) return;
                RouteResolver.PlaceResult picked = mapBarSearchItems.get(position);
                if (layoutMapSearchResults != null) {
                    layoutMapSearchResults.setVisibility(View.GONE);
                }
                mapSearchDraft = "";
                setSearchInputSilently("");
                hideKeyboard();
                launchCarRouteToTarget("", "", picked.lat, picked.lon, picked.name, picked.name);
            });
        }

        if (edtVideoId != null) {
            edtVideoId.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (suppressYtSuggestOnce) return;
                    final String q = s.toString().trim();
                    if (!dualAppMode && (searchBarInMapMode || isRouteExpanded)) {
                        if (pendingMapBarSuggest != null) {
                            mainHandler.removeCallbacks(pendingMapBarSuggest);
                        }
                        final int seq = ++mapBarSuggestSeq;
                        if (q.isEmpty()) {
                            if (layoutMapSearchResults != null) {
                                layoutMapSearchResults.setVisibility(View.GONE);
                            }
                            return;
                        }
                        if (q.startsWith("http://") || q.startsWith("https://")) {
                            return;
                        }
                        showLocalMapSuggestionsImmediate(q);
                        if (q.length() < 2) {
                            return;
                        }
                        Runnable task = () -> {
                            if (routeResolver != null) suggestMapBarPlaces(q, seq);
                        };
                        pendingMapBarSuggest = task;
                        mainHandler.postDelayed(task, 240L);
                    } else {
                        scheduleYtKeywordSuggestions(q);
                    }
                }
            });
        }
    }

    private void setSearchInputSilently(String text) {
        if (edtVideoId == null) return;
        suppressYtSuggestOnce = true;
        String safe = text != null ? text : "";
        edtVideoId.setText(safe);
        edtVideoId.setSelection(safe.length());
        suppressYtSuggestOnce = false;
    }

    private void hideYtSuggestPanel() {
        if (pendingYtSuggest != null) {
            mainHandler.removeCallbacks(pendingYtSuggest);
        }
        ytSuggestSeq++;
        if (layoutYtSuggestResults != null) {
            layoutYtSuggestResults.setVisibility(View.GONE);
        }
    }

    private void setupYtSuggestControls() {
        View btnCloseYtSuggest = findViewById(R.id.btnCloseYtSuggest);
        if (btnCloseYtSuggest != null) {
            btnCloseYtSuggest.setOnClickListener(v -> hideYtSuggestPanel());
        }
        if (listYtSuggestResults != null) {
            ytSuggestAdapter = new ArrayAdapter<String>(this, 0, ytSuggestItems) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    LinearLayout row;
                    ImageView ivIcon;
                    TextView tvKw;
                    TextView tvTag;
                    if (convertView instanceof LinearLayout && convertView.getTag() instanceof Object[]) {
                        row = (LinearLayout) convertView;
                        Object[] tags = (Object[]) convertView.getTag();
                        ivIcon = (ImageView) tags[0];
                        tvKw = (TextView) tags[1];
                        tvTag = (TextView) tags[2];
                    } else {
                        row = new LinearLayout(MainActivity.this);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setBackgroundResource(R.drawable.bg_list_row_selector);
                        row.setPadding(CarPlayIcons.dp(MainActivity.this, 8),
                                CarPlayIcons.dp(MainActivity.this, 7),
                                CarPlayIcons.dp(MainActivity.this, 8),
                                CarPlayIcons.dp(MainActivity.this, 7));

                        ivIcon = new ImageView(MainActivity.this);
                        ivIcon.setScaleType(ImageView.ScaleType.CENTER);
                        int box = CarPlayIcons.dp(MainActivity.this, 26);
                        GradientDrawable bg = new GradientDrawable();
                        bg.setShape(GradientDrawable.OVAL);
                        bg.setColor(0x2CFA2D48);
                        ivIcon.setBackgroundDrawable(bg);
                        ivIcon.setImageDrawable(CarPlayIcons.createGlyph(MainActivity.this, CarPlayIcons.GLYPH_SEARCH, 13, 0xFFFF5269));
                        row.addView(ivIcon, new LinearLayout.LayoutParams(box, box));

                        tvKw = new TextView(MainActivity.this);
                        tvKw.setTextColor(0xFFFFFFFF);
                        tvKw.setTextSize(12.5f);
                        tvKw.setTypeface(tvKw.getTypeface(), android.graphics.Typeface.BOLD);
                        tvKw.setSingleLine(true);
                        tvKw.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        LinearLayout.LayoutParams kwLp = new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        kwLp.leftMargin = CarPlayIcons.dp(MainActivity.this, 8);
                        kwLp.rightMargin = CarPlayIcons.dp(MainActivity.this, 6);
                        row.addView(tvKw, kwLp);

                        tvTag = new TextView(MainActivity.this);
                        tvTag.setTextSize(10f);
                        tvTag.setTextColor(0xFFAEAEB2);
                        row.addView(tvTag);

                        row.setTag(new Object[]{ivIcon, tvKw, tvTag});
                    }
                    String kw = getItem(position);
                    if (kw != null) {
                        tvKw.setText(kw);
                        boolean fromHistory = false;
                        for (int i = 0; i < searchHistory.size(); i++) {
                            if (kw.equalsIgnoreCase(searchHistory.get(i))) {
                                fromHistory = true;
                                break;
                            }
                        }
                        tvTag.setText(fromHistory ? "Đã tìm" : "Gợi ý");
                        tvTag.setTextColor(fromHistory ? 0xFF64D2FF : 0xFFAEAEB2);
                    }
                    return row;
                }
            };
            listYtSuggestResults.setAdapter(ytSuggestAdapter);
            listYtSuggestResults.setOnItemClickListener((parent, view, position, id) -> {
                if (position < 0 || position >= ytSuggestItems.size()) return;
                String picked = ytSuggestItems.get(position);
                hideYtSuggestPanel();
                setSearchInputSilently(picked);
                ytSearchDraft = picked;
                handleSearchOrPlay();
            });
        }
    }

    private void scheduleYtKeywordSuggestions(final String q) {
        if (pendingYtSuggest != null) {
            mainHandler.removeCallbacks(pendingYtSuggest);
        }
        final int seq = ++ytSuggestSeq;
        if (q.isEmpty() || q.startsWith("http://") || q.startsWith("https://")
                || YouTubeResolver.extractVideoId(q) != null) {
            if (layoutYtSuggestResults != null) {
                layoutYtSuggestResults.setVisibility(View.GONE);
            }
            return;
        }
        final List<String> localMatches = buildLocalYtSuggestions(q);
        updateYtSuggestUi(q, localMatches);

        Runnable task = () -> ytResolver.suggestKeywords(q, cloudList -> {
            if (isFinishing() || (!dualAppMode && (searchBarInMapMode || isRouteExpanded)) || seq != ytSuggestSeq) return;
            List<String> merged = new ArrayList<>();
            if (cloudList != null) {
                for (String s : cloudList) {
                    if (s != null && !s.trim().isEmpty() && !containsIgnoreCase(merged, s.trim())) {
                        merged.add(s.trim());
                    }
                }
            }
            for (String loc : localMatches) {
                if (!containsIgnoreCase(merged, loc)) {
                    merged.add(loc);
                }
                if (merged.size() >= 10) break;
            }
            if (merged.isEmpty()) {
                merged.addAll(localMatches);
            }
            if (merged.size() > 10) {
                merged = new ArrayList<>(merged.subList(0, 10));
            }
            updateYtSuggestUi(q, merged);
        });
        pendingYtSuggest = task;
        mainHandler.postDelayed(task, 200L);
    }

    private void updateYtSuggestUi(String q, List<String> items) {
        ytSuggestItems.clear();
        if (items != null) {
            ytSuggestItems.addAll(items);
        }
        if (ytSuggestAdapter != null) {
            ytSuggestAdapter.notifyDataSetChanged();
        }
        if (txtYtSuggestHeader != null) {
            txtYtSuggestHeader.setText("Gợi ý cho \"" + q + "\" (chạm để tìm)");
        }
        if (layoutYtSuggestResults != null) {
            boolean show = !ytSuggestItems.isEmpty();
            layoutYtSuggestResults.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                layoutYtSuggestResults.bringToFront();
            }
        }
    }

    private List<String> buildLocalYtSuggestions(String q) {
        String normQ = RouteResolver.foldVietnamese(q);
        List<String> startsWith = new ArrayList<>();
        List<String> contains = new ArrayList<>();
        if (normQ.isEmpty()) return startsWith;

        List<String> pool = new ArrayList<>();
        for (int i = 0; i < searchHistory.size(); i++) {
            pool.add(searchHistory.get(i));
        }
        for (int i = 0; i < playedTrackHistory.size(); i++) {
            String t = playedTrackHistory.get(i).title;
            if (t != null && !t.trim().isEmpty()) {
                pool.add(t.trim());
            }
        }
        for (String p : LOCAL_YT_POPULAR_KEYWORDS) {
            pool.add(p);
        }

        for (int i = 0; i < pool.size(); i++) {
            String cand = pool.get(i);
            if (cand == null) continue;
            cand = cand.trim();
            if (cand.isEmpty()) continue;
            String normCand = RouteResolver.foldVietnamese(cand);
            if (normCand.startsWith(normQ)) {
                if (!containsIgnoreCase(startsWith, cand)) startsWith.add(cand);
            } else if (normCand.contains(normQ)) {
                if (!containsIgnoreCase(startsWith, cand) && !containsIgnoreCase(contains, cand)) {
                    contains.add(cand);
                }
            }
        }
        List<String> out = new ArrayList<>(startsWith);
        for (int i = 0; i < contains.size() && out.size() < 8; i++) {
            out.add(contains.get(i));
        }
        if (out.size() > 8) {
            return new ArrayList<>(out.subList(0, 8));
        }
        return out;
    }

    private static boolean containsIgnoreCase(List<String> list, String value) {
        for (int i = 0; i < list.size(); i++) {
            if (value.equalsIgnoreCase(list.get(i))) return true;
        }
        return false;
    }

    private static String makePlaceKey(RouteResolver.PlaceResult p) {
        if (p == null) return "";
        String n = p.name != null ? p.name.trim().toLowerCase(Locale.ROOT) : "";
        return n + "|" + String.format(Locale.US, "%.3f,%.3f", p.lat, p.lon);
    }

    private void rebuildMapRecentKeySet(List<RouteResolver.PlaceResult> recents) {
        mapRecentKeys.clear();
        if (recents == null) return;
        for (RouteResolver.PlaceResult p : recents) {
            mapRecentKeys.add(makePlaceKey(p));
        }
    }

    private void showRecentMapDestinationsIfAvailable() {
        List<RouteResolver.PlaceResult> recents = loadRecentDestPlaces();
        rebuildMapRecentKeySet(recents);
        if (recents.isEmpty()) return;
        mapBarSearchItems.clear();
        mapBarSearchItems.addAll(recents);
        if (mapBarSearchAdapter != null) mapBarSearchAdapter.notifyDataSetChanged();
        if (txtMapSearchHeader != null) {
            txtMapSearchHeader.setText("Điểm đến gần đây (chạm để dẫn đường)");
        }
        if (layoutMapSearchResults != null) {
            layoutMapSearchResults.setVisibility(View.VISIBLE);
            layoutMapSearchResults.bringToFront();
        }
    }

    private void showLocalMapSuggestionsImmediate(String q) {
        String normQ = RouteResolver.foldVietnamese(q);
        List<RouteResolver.PlaceResult> recents = loadRecentDestPlaces();
        rebuildMapRecentKeySet(recents);
        List<RouteResolver.PlaceResult> matches = new ArrayList<>();
        for (RouteResolver.PlaceResult r : recents) {
            if (r == null || r.name == null) continue;
            if (RouteResolver.foldVietnamese(r.name).contains(normQ)
                    || (r.subtitle != null && RouteResolver.foldVietnamese(r.subtitle).contains(normQ))) {
                matches.add(r);
            }
        }
        mapBarSearchItems.clear();
        mapBarSearchItems.addAll(matches);
        if (mapBarSearchAdapter != null) mapBarSearchAdapter.notifyDataSetChanged();
        if (layoutMapSearchResults != null) {
            if (!matches.isEmpty()) {
                if (txtMapSearchHeader != null) {
                    txtMapSearchHeader.setText("Gợi ý cho \"" + q + "\" (chạm để dẫn đường)");
                }
                layoutMapSearchResults.setVisibility(View.VISIBLE);
                layoutMapSearchResults.bringToFront();
            } else if (q.length() >= 2 && txtMapSearchHeader != null) {
                txtMapSearchHeader.setText("Đang gợi ý điểm đến cho \"" + q + "\"...");
                layoutMapSearchResults.setVisibility(View.VISIBLE);
                layoutMapSearchResults.bringToFront();
            }
        }
    }

    private void handleMapBarSearch() {
        if (routeResolver == null) {
            Toast.makeText(this, "Đang khởi tạo bản đồ, vui lòng đợi 1 giây...", Toast.LENGTH_SHORT).show();
            return;
        }
        String q = edtVideoId != null ? edtVideoId.getText().toString().trim() : "";
        if (q.isEmpty()) {
            showCarRoutePlannerDialog();
            return;
        }
        hideKeyboard();
        if (q.startsWith("http://") || q.startsWith("https://")) {
            if (layoutMapSearchResults != null) {
                layoutMapSearchResults.setVisibility(View.GONE);
            }
            launchCarRouteToTarget("", "", Double.NaN, Double.NaN, "", q);
            return;
        }
        final int seq = ++mapBarSuggestSeq;
        if (txtMapSearchHeader != null) {
            txtMapSearchHeader.setText("Đang tìm điểm đến \"" + q + "\"...");
        }
        if (layoutMapSearchResults != null) {
            layoutMapSearchResults.setVisibility(View.VISIBLE);
        }
        fetchMapBarPlaces(q, seq);
    }

    /** Gợi ý khi đang gõ: hiện ngay những gì có sẵn trong máy, kết quả từ mạng bổ sung sau. */
    private void suggestMapBarPlaces(final String q, final int seq) {
        CarThreads.start("place-search", CarThreads.WAITED_FOR, () -> {
            try {
                routeResolver.suggestPlaces(q, lastCarLat, lastCarLon, hasLastGpsFix, (places, complete) -> {
                    if (places.isEmpty() && !complete) return;
                    mainHandler.post(() -> {
                        if (!places.isEmpty()) {
                            showMapBarPlaces(places, seq, "Gợi ý cho \"" + q + "\" (chạm để dẫn đường)");
                        } else if (seq == mapBarSuggestSeq && mapBarSearchItems.isEmpty()) {
                            setTextIfChanged(txtMapSearchHeader, "Chưa thấy gợi ý, bấm \"Tìm đường\" để tìm kỹ hơn");
                        }
                    });
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void fetchMapBarPlaces(final String q, final int seq) {
        CarThreads.start("place-search", CarThreads.WAITED_FOR, () -> {
            try {
                final List<RouteResolver.PlaceResult> found = routeResolver.searchPlacesBlocking(
                        q, lastCarLat, lastCarLon, hasLastGpsFix);
                mainHandler.post(() -> {
                    if (!found.isEmpty()) {
                        showMapBarPlaces(found, seq, "Tìm thấy " + found.size() + " điểm đến (chạm để dẫn đường)");
                    } else if (!isFinishing() && isRouteExpanded && seq == mapBarSuggestSeq) {
                        if (layoutMapSearchResults != null) {
                            layoutMapSearchResults.setVisibility(View.GONE);
                        }
                        launchCarRouteToTarget("", "", Double.NaN, Double.NaN, "", q);
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void showMapBarPlaces(List<RouteResolver.PlaceResult> places, int seq, String header) {
        if (isFinishing() || !isRouteExpanded || seq != mapBarSuggestSeq) return;
        rebuildMapRecentKeySet(loadRecentDestPlaces());
        mapBarSearchItems.clear();
        mapBarSearchItems.addAll(places);
        if (mapBarSearchAdapter != null) mapBarSearchAdapter.notifyDataSetChanged();
        setTextIfChanged(txtMapSearchHeader, header);
        if (layoutMapSearchResults != null && layoutMapSearchResults.getVisibility() != View.VISIBLE) {
            layoutMapSearchResults.setVisibility(View.VISIBLE);
            layoutMapSearchResults.bringToFront();
        }
    }

    /** Gọi lúc người lái mở ô tìm đường, để khi gõ xong thì máy đã sẵn sàng. */
    private void prepareRouteSearch() {
        if (routeResolver != null) routeResolver.prepareForSearch(lastCarLat, lastCarLon, hasLastGpsFix);
    }

    private void loadYouTubeHistories() {
        searchHistory.clear();
        playedTrackHistory.clear();
        recentPlayedVideoIds.clear();
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            JSONArray sArr = new JSONArray(prefs.getString(KEY_YT_SEARCH_HISTORY, "[]"));
            for (int i = 0; i < sArr.length() && searchHistory.size() < 20; i++) {
                String kw = sArr.optString(i, "").trim();
                if (!kw.isEmpty()) searchHistory.add(kw);
            }
            JSONArray pArr = new JSONArray(prefs.getString(KEY_YT_PLAY_HISTORY, "[]"));
            for (int i = 0; i < pArr.length() && playedTrackHistory.size() < 30; i++) {
                JSONObject o = pArr.optJSONObject(i);
                if (o == null) continue;
                String vid = o.optString("vid", "").trim();
                String title = o.optString("title", "").trim();
                String author = o.optString("author", "YouTube").trim();
                String cid = o.optString("cid", "").trim();
                String dur = o.optString("dur", "").trim();
                String pub = o.optString("pub", "").trim();
                String views = o.optString("views", "").trim();
                if (pub.isEmpty()) pub = "Đã nghe";
                if (!vid.isEmpty() && !title.isEmpty()) {
                    playedTrackHistory.add(new YouTubeResolver.SearchItem(vid, title, author, dur, pub, cid, views));
                    if (!recentPlayedVideoIds.contains(vid)) {
                        recentPlayedVideoIds.add(vid);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        renderWelcomeSearchChips();
        updateShowResultsButtonState();
        refreshYtHistoryJsonCache();
    }

    private void saveSearchHistoryPrefs() {
        try {
            JSONArray arr = new JSONArray();
            for (String kw : searchHistory) {
                arr.put(kw);
            }
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_YT_SEARCH_HISTORY, arr.toString())
                    .apply();
        } catch (Exception ignored) {
        }
        refreshYtHistoryJsonCache();
    }

    private void savePlayHistoryPrefs() {
        try {
            JSONArray arr = new JSONArray();
            int start = Math.max(0, playedTrackHistory.size() - 30);
            for (int i = start; i < playedTrackHistory.size(); i++) {
                YouTubeResolver.SearchItem it = playedTrackHistory.get(i);
                JSONObject o = new JSONObject();
                o.put("vid", it.videoId);
                o.put("title", it.title);
                o.put("author", it.author);
                o.put("cid", it.channelId);
                o.put("dur", it.durationText != null ? it.durationText : "");
                o.put("pub", it.publishedText != null ? it.publishedText : "");
                o.put("views", it.viewCountText != null ? it.viewCountText : "");
                arr.put(o);
            }
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_YT_PLAY_HISTORY, arr.toString())
                    .apply();
        } catch (Exception ignored) {
        }
        refreshYtHistoryJsonCache();
    }

    private void refreshYtHistoryJsonCache() {
        try {
            JSONObject root = new JSONObject();
            root.put("ok", true);
            JSONArray resArr = new JSONArray();
            for (YouTubeResolver.SearchItem it : currentResults) {
                JSONObject o = new JSONObject();
                o.put("videoId", it.videoId);
                o.put("title", it.title);
                o.put("author", it.author);
                o.put("duration", it.durationText);
                resArr.put(o);
            }
            JSONArray playArr = new JSONArray();
            for (int i = playedTrackHistory.size() - 1; i >= 0; i--) {
                YouTubeResolver.SearchItem it = playedTrackHistory.get(i);
                JSONObject o = new JSONObject();
                o.put("videoId", it.videoId);
                o.put("title", it.title);
                o.put("author", it.author);
                o.put("duration", it.durationText != null ? it.durationText : "");
                playArr.put(o);
            }
            JSONArray searchArr = new JSONArray();
            for (String kw : searchHistory) {
                searchArr.put(kw);
            }
            root.put("results", resArr);
            root.put("played", playArr);
            root.put("searches", searchArr);
            cachedYtHistoryJson = root.toString();
        } catch (Exception ignored) {
        }
    }

    private void recordSearchQuery(String query) {
        if (query == null) return;
        String clean = query.trim();
        if (clean.length() < 2) return;
        for (int i = searchHistory.size() - 1; i >= 0; i--) {
            if (searchHistory.get(i).equalsIgnoreCase(clean)) {
                searchHistory.remove(i);
            }
        }
        searchHistory.add(0, clean);
        while (searchHistory.size() > 20) {
            searchHistory.remove(searchHistory.size() - 1);
        }
        ytHomeFeedDirty = true;
        saveSearchHistoryPrefs();
        renderWelcomeSearchChips();
        updateShowResultsButtonState();
        if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE
                && activeSearchPanelTab == HISTORY_TAB_SEARCHES) {
            refreshSearchPanelList();
        }
    }

    private static final String[][] CURATED_WELCOME_TOPICS = new String[][]{
            {"", "Tất cả"},
            {"Nhạc trẻ remix", "Nhạc Trẻ Remix"},
            {"Liên khúc Bolero trữ tình", "Bolero Trữ Tình"},
            {"Lofi chill lái xe", "Lofi Chill"},
            {"Sơn Tùng MTP", "Sơn Tùng M-TP"},
            {"Nhạc vàng bất hủ", "Nhạc Vàng"},
            {"Nhạc miền tây", "Miền Tây"}
    };

    private void setupYouTubeNavRail() {
        if (imgYtNavHome != null) {
            imgYtNavHome.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HOME, 17, 0xFFFFFFFF));
        }
        if (imgYtNavHistory != null) {
            imgYtNavHistory.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HISTORY, 17, 0xFFA8ADB5));
        }
        if (imgYtNavPlaylist != null) {
            imgYtNavPlaylist.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_PLAYLIST, 17, 0xFFA8ADB5));
        }
        if (imgYtNavFavorite != null) {
            imgYtNavFavorite.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HEART_FILLED, 16, 0xFF54D0A6));
        }
        if (imgYtNavChannel != null) {
            imgYtNavChannel.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_CHANNEL, 17, 0xFF38BDF8));
        }
        if (imgYtNavLocal != null) {
            imgYtNavLocal.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_LOCAL, 17, 0xFF54D0A6));
        }
        if (btnYtNavHome != null) btnYtNavHome.setOnClickListener(v -> switchYtNavTab(YT_NAV_HOME));
        if (btnYtNavHistory != null) btnYtNavHistory.setOnClickListener(v -> switchYtNavTab(YT_NAV_HISTORY));
        if (txtYtNavYouHeader != null) txtYtNavYouHeader.setOnClickListener(v -> switchYtNavTab(YT_NAV_HISTORY));
        if (btnYtNavPlaylists != null) btnYtNavPlaylists.setOnClickListener(v -> switchYtNavTab(YT_NAV_PLAYLISTS));
        if (btnYtNavFavorites != null) btnYtNavFavorites.setOnClickListener(v -> switchYtNavTab(YT_NAV_FAVORITES));
        if (btnYtNavChannels != null) btnYtNavChannels.setOnClickListener(v -> switchYtNavTab(YT_NAV_CHANNELS));
        if (btnYtNavLocal != null) btnYtNavLocal.setOnClickListener(v -> switchYtNavTab(YT_NAV_LOCAL));
        updateYouTubeNavHighlights();
    }

    private void switchYtNavTab(int tab) {
        returnToAudioStageOnChannelBack = false;
        switchYtNavTabInternal(tab, true);
    }

    private void switchYtNavTabInternal(int tab, boolean pushHistory) {
        if (pushHistory && activeYtNavTab != tab) {
            if (ytTabBackStack.isEmpty() || ytTabBackStack.get(ytTabBackStack.size() - 1) != activeYtNavTab) {
                ytTabBackStack.add(activeYtNavTab);
                if (ytTabBackStack.size() > 10) ytTabBackStack.remove(0);
            }
        }
        activeYtNavTab = tab;
        if (tab != YT_NAV_CHANNELS) {
            openChannelId = "";
            openChannelName = "";
        }
        if (tab == YT_NAV_LOCAL && localMediaItems.isEmpty() && hasLocalMediaPermission()) {
            loadLocalMediaAsync(false);
        } else if (tab == YT_NAV_LOCAL && !hasLocalMediaPermission()) {
            requestLocalMediaPermissions();
        }
        if (tab == YT_NAV_HOME && (ytHomeLoadedItems.isEmpty() || (ytHomeFeedDirty && selectedHomeTopicQuery.isEmpty()))) {
            loadYouTubeHomeFeed(ytHomeFeedDirty);
        }
        updateYouTubeNavHighlights();
        renderWelcomeSearchChips();
        updateYouTubeTopBarReturnHomeUi();
    }

    private void returnToYouTubeHub(int tab) {
        if (tab != YT_NAV_CHANNELS) {
            returnToAudioStageOnChannelBack = false;
        }
        if (sideKeyboardVisible) hideOneSideKeyboard();
        if (layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE) {
            hideRemoteSheet();
        }
        if (isShowingWallpaperPicker) showWallpaperPickerPage(false, false);
        if (isShowingAppGrid) showAppGridPage(false);
        if (layoutMapTypePopover != null) layoutMapTypePopover.setVisibility(View.GONE);
        if (layoutMapStepsSheet != null) layoutMapStepsSheet.setVisibility(View.GONE);
        if (layoutMapSearchResults != null) layoutMapSearchResults.setVisibility(View.GONE);
        if (isRouteExpanded && !dualAppMode) setRouteExpanded(false);
        hideYtSuggestPanel();
        if (layoutSearchResults != null) {
            layoutSearchResults.setVisibility(View.GONE);
        }
        if (layoutAudioStage != null) {
            layoutAudioStage.setVisibility(View.GONE);
        }
        if (playerView != null) playerView.setVisibility(View.GONE);
        if (playerViewTexture != null) playerViewTexture.setVisibility(View.GONE);
        if (youtubeWebView != null) youtubeWebView.setVisibility(View.GONE);
        if (layoutIdleWelcome != null) {
            layoutIdleWelcome.setVisibility(View.VISIBLE);
        }
        if (tab == YT_NAV_HOME) {
            ytTabBackStack.clear();
        }
        switchYtNavTabInternal(tab, false);
        updateYouTubeGridColumnsDeferred();
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void updateYouTubeTopBarReturnHomeUi() {
        if (btnYtTopHome != null) {
            boolean welcomeVisible = layoutIdleWelcome != null && layoutIdleWelcome.getVisibility() == View.VISIBLE;
            boolean searchVisible = layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE;
            boolean audioVisible = layoutAudioStage != null && layoutAudioStage.getVisibility() == View.VISIBLE;
            boolean atYtHome = (!isRouteExpanded || dualAppMode)
                    && !isShowingAppGrid
                    && !isShowingWallpaperPicker
                    && !searchVisible
                    && !audioVisible
                    && welcomeVisible
                    && activeYtNavTab == YT_NAV_HOME
                    && selectedHomeTopicQuery.isEmpty();
            btnYtTopHome.setVisibility(atYtHome ? View.GONE : View.VISIBLE);
        }
        updateDownloadButtonsUi();
        updateMediaBackButtonUi();
    }

    private boolean canMediaCardStepBack() {
        if (sideKeyboardVisible) return true;
        if (isShowingWallpaperPicker || isShowingAppGrid) return true;
        if (layoutYtSuggestResults != null && layoutYtSuggestResults.getVisibility() == View.VISIBLE) return true;
        if (layoutMapSearchResults != null && layoutMapSearchResults.getVisibility() == View.VISIBLE) return true;
        if (isRouteExpanded && !dualAppMode) return true;
        if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE) return true;
        if (layoutIdleWelcome == null || layoutIdleWelcome.getVisibility() != View.VISIBLE) return true;
        if (activeYtNavTab == YT_NAV_CHANNELS && !openChannelName.isEmpty()) return true;
        if (returnToAudioStageOnChannelBack && activeYtNavTab == YT_NAV_CHANNELS && hasActiveTrackLoaded()) return true;
        if (activeYtNavTab != YT_NAV_HOME) return true;
        return !selectedHomeTopicQuery.isEmpty();
    }

    private void updateMediaBackButtonUi() {
        if (btnMediaBack == null) return;
        boolean canBack = canMediaCardStepBack();
        btnMediaBack.setAlpha(canBack ? 1.0f : 0.45f);
    }

    private void handleMediaCardBack() {
        if (sideKeyboardVisible) {
            hideOneSideKeyboard();
            return;
        }
        if (isShowingWallpaperPicker) {
            showWallpaperPickerPage(false, false);
            updateYouTubeTopBarReturnHomeUi();
            return;
        }
        if (isShowingAppGrid) {
            showAppGridPage(false);
            updateYouTubeTopBarReturnHomeUi();
            return;
        }
        if (layoutYtSuggestResults != null && layoutYtSuggestResults.getVisibility() == View.VISIBLE) {
            hideYtSuggestPanel();
            updateMediaBackButtonUi();
            return;
        }
        if (layoutMapSearchResults != null && layoutMapSearchResults.getVisibility() == View.VISIBLE) {
            layoutMapSearchResults.setVisibility(View.GONE);
            updateMediaBackButtonUi();
            return;
        }
        if (isRouteExpanded && !dualAppMode) {
            if (layoutMapTypePopover != null && layoutMapTypePopover.getVisibility() == View.VISIBLE) {
                layoutMapTypePopover.setVisibility(View.GONE);
                return;
            }
            if (layoutMapStepsSheet != null && layoutMapStepsSheet.getVisibility() == View.VISIBLE) {
                layoutMapStepsSheet.setVisibility(View.GONE);
                return;
            }
            if (routePreviewVisible) {
                showRoutePreviewPanel(false);
                return;
            }
            setRouteExpanded(false);
            return;
        }
        if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE) {
            hideSearchPanelSafely();
            return;
        }
        if (layoutIdleWelcome == null || layoutIdleWelcome.getVisibility() != View.VISIBLE) {
            if (cameFromSearchResults && !currentResults.isEmpty()) {
                cameFromSearchResults = false;
                showYouTubeHistoryPanel(HISTORY_TAB_RESULTS);
            } else {
                returnToYouTubeHub(activeYtNavTab);
            }
            return;
        }
        if (activeYtNavTab == YT_NAV_CHANNELS && !openChannelName.isEmpty()) {
            openChannelId = "";
            openChannelName = "";
            if (returnToAudioStageOnChannelBack && hasActiveTrackLoaded()) {
                returnToAudioStageOnChannelBack = false;
                if (layoutIdleWelcome != null) {
                    layoutIdleWelcome.setVisibility(View.GONE);
                }
                updateAudioStageUi();
                updateYouTubeTopBarReturnHomeUi();
                updateDockHighlights();
                return;
            }
            if (!ytTabBackStack.isEmpty()) {
                int prev = ytTabBackStack.remove(ytTabBackStack.size() - 1);
                if (prev != YT_NAV_CHANNELS) {
                    switchYtNavTabInternal(prev, false);
                    return;
                }
            }
            renderWelcomePlayedFeed();
            updateMediaBackButtonUi();
            return;
        }
        if (activeYtNavTab == YT_NAV_CHANNELS && returnToAudioStageOnChannelBack && hasActiveTrackLoaded()) {
            returnToAudioStageOnChannelBack = false;
            openChannelId = "";
            openChannelName = "";
            if (layoutIdleWelcome != null) {
                layoutIdleWelcome.setVisibility(View.GONE);
            }
            updateAudioStageUi();
            updateYouTubeTopBarReturnHomeUi();
            updateDockHighlights();
            return;
        }
        if (activeYtNavTab != YT_NAV_HOME) {
            int prev = !ytTabBackStack.isEmpty() ? ytTabBackStack.remove(ytTabBackStack.size() - 1) : YT_NAV_HOME;
            switchYtNavTabInternal(prev, false);
            return;
        }
        if (!selectedHomeTopicQuery.isEmpty()) {
            selectedHomeTopicQuery = "";
            renderWelcomeSearchChips();
            loadYouTubeHomeFeed(true);
            return;
        }
        updateYouTubeTopBarReturnHomeUi();
        Toast.makeText(this, "Đang ở Trang chủ", Toast.LENGTH_SHORT).show();
    }

    private void updateYouTubeNavHighlights() {
        applyNavTabPill(btnYtNavHome, txtYtNavHome, activeYtNavTab == YT_NAV_HOME, 0xFFFFFFFF);
        applyNavTabPill(btnYtNavHistory, txtYtNavHistory, activeYtNavTab == YT_NAV_HISTORY, 0xFFFFFFFF);
        applyNavTabPill(btnYtNavPlaylists, txtYtNavPlaylists, activeYtNavTab == YT_NAV_PLAYLISTS, 0xFFFFFFFF);
        applyNavTabPill(btnYtNavFavorites, txtYtNavFavorites, activeYtNavTab == YT_NAV_FAVORITES, YouTubeCardAdapter.COLOR_SC_ORANGE);
        applyNavTabPill(btnYtNavChannels, txtYtNavChannels, activeYtNavTab == YT_NAV_CHANNELS, 0xFF60A5FA);
        applyNavTabPill(btnYtNavLocal, txtYtNavLocal, activeYtNavTab == YT_NAV_LOCAL, 0xFF54D0A6);
    }

    private static void applyNavTabPill(
            View container, TextView label, boolean active, int activeColor) {
        if (container != null) {
            if (active) {
                container.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(
                        container.getContext(), 0xFF23252A, 0x55FF5500, 10));
            } else {
                container.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                        container.getContext(), 0x00000000, 0xFF23252A, 0, 10));
            }
        }
        if (label != null) {
            label.setTextColor(active ? activeColor : 0xFF9CA3AF);
            label.setTypeface(label.getTypeface(), active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    private boolean hasPersonalizedHistorySeeds() {
        if (!playedTrackHistory.isEmpty() || !searchHistory.isEmpty()) return true;
        return ytLibrary != null && !ytLibrary.getFavorites().isEmpty();
    }

    private final Runnable homeFeedRetryTask = () -> {
        if (isFinishing() || !ytHomeFeedFailed || ytHomeLoading) return;
        loadYouTubeHomeFeed(false);
    };

    private void loadYouTubeHomeFeed(boolean forceNetwork) {
        if (ytLibrary != null && ytHomeLoadedItems.isEmpty() && selectedHomeTopicQuery.isEmpty()) {
            List<YouTubeResolver.SearchItem> cached = ytLibrary.getHomeCache();
            if (!cached.isEmpty()) {
                ytHomeLoadedItems.addAll(cached);
                if (activeYtNavTab == YT_NAV_HOME) {
                    renderWelcomePlayedFeed();
                }
            }
        }
        boolean hasSeeds = hasPersonalizedHistorySeeds();
        boolean needsInitialPersonalized = hasSeeds && !ytHomePersonalizedRefreshed && selectedHomeTopicQuery.isEmpty();
        if (!forceNetwork && !ytHomeLoadedItems.isEmpty() && selectedHomeTopicQuery.isEmpty()
                && !ytHomeFeedDirty && !needsInitialPersonalized) {
            return;
        }
        if (ytResolver == null) return;
        final int seq = ++ytFeedSeq;
        final boolean isAllHome = selectedHomeTopicQuery.isEmpty();
        ytHomeLoading = true;
        if (isAllHome) {
            ytHomeFeedDirty = false;
            if (hasSeeds) ytHomePersonalizedRefreshed = true;
        }
        if (activeYtNavTab == YT_NAV_HOME) {
            renderWelcomePlayedFeed();
        }
        YouTubeResolver.SearchCallback cb = new YouTubeResolver.SearchCallback() {
            @Override
            public void onSuccess(List<YouTubeResolver.SearchItem> items) {
                if (isFinishing() || seq != ytFeedSeq) return;
                ytHomeLoading = false;
                ytHomeFeedFailed = false;
                ytHomeFeedRetries = 0;
                if (items != null && !items.isEmpty()) {
                    ytHomeLoadedItems.clear();
                    ytHomeLoadedItems.addAll(items);
                    if (ytLibrary != null && isAllHome) {
                        ytLibrary.saveHomeCache(items);
                    }
                }
                if (activeYtNavTab == YT_NAV_HOME) {
                    renderWelcomePlayedFeed();
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || seq != ytFeedSeq) return;
                ytHomeLoading = false;
                ytHomeFeedFailed = true;
                if (isAllHome) {
                    ytHomeFeedDirty = true;
                    ytHomePersonalizedRefreshed = false;
                }
                if (activeYtNavTab == YT_NAV_HOME) {
                    renderWelcomePlayedFeed();
                }
                if (ytHomeFeedRetries < 4) {
                    mainHandler.removeCallbacks(homeFeedRetryTask);
                    mainHandler.postDelayed(homeFeedRetryTask, 15_000L << ytHomeFeedRetries++);
                }
            }
        };
        if (isAllHome && hasSeeds) {
            List<YouTubeResolver.SearchItem> favs = ytLibrary != null
                    ? ytLibrary.getFavorites() : Collections.<YouTubeResolver.SearchItem>emptyList();
            ytResolver.fetchPersonalizedHomeFeed(playedTrackHistory, searchHistory, favs, cb);
        } else {
            ytResolver.fetchHomeFeed(selectedHomeTopicQuery, cb);
        }
    }

    private void openYouTubeChannel(String channelId, String channelName) {
        String cleanName = YouTubeLibraryStore.sanitizeChannelName(channelName);
        if (cleanName.isEmpty() && (channelId == null || channelId.isEmpty())) {
            Toast.makeText(this, "Video này chưa có thông tin kênh", Toast.LENGTH_SHORT).show();
            return;
        }
        if (ytResolver == null) {
            Toast.makeText(this, "YouTube đang khởi động, bấm lại sau vài giây", Toast.LENGTH_SHORT).show();
            return;
        }
        if (cleanName.isEmpty()) cleanName = "Kênh YouTube";
        openChannelId = channelId != null ? channelId.trim() : "";
        openChannelName = cleanName;
        openChannelVideos.clear();

        if (ytLibrary != null) {
            ytLibrary.recordRecentChannel(openChannelId, openChannelName, "");
        }
        if (layoutSearchResults != null) {
            layoutSearchResults.setVisibility(View.GONE);
        }
        if (layoutAudioStage != null) {
            layoutAudioStage.setVisibility(View.GONE);
        }
        if (layoutIdleWelcome != null) {
            layoutIdleWelcome.setVisibility(View.VISIBLE);
        }
        if (activeYtNavTab != YT_NAV_CHANNELS
                && (ytTabBackStack.isEmpty() || ytTabBackStack.get(ytTabBackStack.size() - 1) != activeYtNavTab)) {
            ytTabBackStack.add(activeYtNavTab);
            if (ytTabBackStack.size() > 10) ytTabBackStack.remove(0);
        }
        activeYtNavTab = YT_NAV_CHANNELS;
        updateYouTubeNavHighlights();
        updateYouTubeTopBarReturnHomeUi();
        renderWelcomeSearchChips();

        final int seq = ++ytFeedSeq;
        ytHomeLoading = true;
        renderWelcomePlayedFeed();
        ytResolver.fetchChannelVideos(openChannelId, openChannelName, new YouTubeResolver.SearchCallback() {
            @Override
            public void onSuccess(List<YouTubeResolver.SearchItem> items) {
                if (isFinishing() || seq != ytFeedSeq) return;
                ytHomeLoading = false;
                openChannelVideos.clear();
                if (items != null) {
                    openChannelVideos.addAll(items);
                    if (!items.isEmpty() && openChannelId.isEmpty() && !items.get(0).channelId.isEmpty()) {
                        openChannelId = items.get(0).channelId;
                    }
                }
                if (activeYtNavTab == YT_NAV_CHANNELS && !openChannelName.isEmpty()) {
                    renderWelcomePlayedFeed();
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || seq != ytFeedSeq) return;
                ytHomeLoading = false;
                if (activeYtNavTab == YT_NAV_CHANNELS && !openChannelName.isEmpty()) {
                    renderWelcomePlayedFeed();
                }
            }
        });
    }

    private void renderWelcomeSearchChips() {
        if (scrollWelcomeSearchHistory == null || layoutWelcomeSearchChips == null) {
            renderWelcomePlayedFeed();
            return;
        }
        layoutWelcomeSearchChips.removeAllViews();
        if (activeYtNavTab == YT_NAV_HOME) {
            scrollWelcomeSearchHistory.setVisibility(View.VISIBLE);
            List<String> added = new ArrayList<>();
            int idx = 0;
            addHomeFilterChip("Tất cả", "", idx++ == 0, selectedHomeTopicQuery.isEmpty());
            added.add("");
            int recentCount = 0;
            for (String kw : searchHistory) {
                if (recentCount >= 5) break;
                if (added.contains(kw.toLowerCase(Locale.ROOT))) continue;
                boolean active = selectedHomeTopicQuery.equalsIgnoreCase(kw);
                addHomeFilterChip("🕒 " + kw, kw, idx++ == 0, active);
                added.add(kw.toLowerCase(Locale.ROOT));
                recentCount++;
            }
            for (String[] topic : CURATED_WELCOME_TOPICS) {
                if (topic[0].isEmpty() || added.contains(topic[0].toLowerCase(Locale.ROOT))) continue;
                boolean active = selectedHomeTopicQuery.equalsIgnoreCase(topic[0]);
                addHomeFilterChip(topic[1], topic[0], idx++ == 0, active);
                added.add(topic[0].toLowerCase(Locale.ROOT));
            }
        } else if (activeYtNavTab == YT_NAV_PLAYLISTS && ytLibrary != null) {
            List<YouTubeLibraryStore.Playlist> pls = ytLibrary.getPlaylists();
            scrollWelcomeSearchHistory.setVisibility(pls.isEmpty() ? View.GONE : View.VISIBLE);
            if (!pls.isEmpty() && (selectedPlaylistId.isEmpty() || ytLibrary.findPlaylistById(selectedPlaylistId) == null)) {
                selectedPlaylistId = pls.get(0).id;
            }
            for (int i = 0; i < pls.size(); i++) {
                final YouTubeLibraryStore.Playlist pl = pls.get(i);
                boolean act = pl.id.equals(selectedPlaylistId);
                addSimpleChip(pl.name + " (" + pl.items.size() + ")", i == 0, act, v -> {
                    selectedPlaylistId = pl.id;
                    renderWelcomeSearchChips();
                });
            }
        } else {
            scrollWelcomeSearchHistory.setVisibility(View.GONE);
        }
        renderWelcomePlayedFeed();
    }

    private void addHomeFilterChip(String label, final String topicQuery, boolean isFirst, boolean active) {
        addSimpleChip(label, isFirst, active, v -> {
            selectedHomeTopicQuery = topicQuery;
            renderWelcomeSearchChips();
            loadYouTubeHomeFeed(true);
        });
    }

    private void addSimpleChip(String label, boolean isFirst, boolean active, View.OnClickListener listener) {
        if (layoutWelcomeSearchChips == null) return;
        Button chip = new Button(this);
        chip.setAllCaps(false);
        chip.setSingleLine(true);
        chip.setText(label);
        chip.setTextColor(active ? 0xFFFFFFFF : 0xFFD1D5DB);
        chip.setTextSize(12.5f);
        chip.setTypeface(chip.getTypeface(), active ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        if (active) {
            chip.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(
                    this, YouTubeCardAdapter.COLOR_SC_ORANGE, 0, 16));
        } else {
            chip.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, YouTubeCardAdapter.COLOR_PILL_BG, YouTubeCardAdapter.COLOR_PILL_PRESSED,
                    YouTubeCardAdapter.COLOR_PILL_STROKE, 16));
        }
        chip.setPadding(CarPlayIcons.dp(this, 12), 0, CarPlayIcons.dp(this, 12), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, CarPlayIcons.dp(this, 32));
        if (!isFirst) lp.leftMargin = CarPlayIcons.dp(this, 6);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(listener);
        layoutWelcomeSearchChips.addView(chip);
    }

    private void renderWelcomePlayedFeed() {
        if (gridYtHomeFeed == null) return;
        welcomeFeedItems.clear();
        if (btnYtActionSecondary != null) btnYtActionSecondary.setVisibility(View.GONE);
        if (btnYtActionPrimary != null) btnYtActionPrimary.setVisibility(View.GONE);
        if (txtWelcomeFeedHeader != null) {
            txtWelcomeFeedHeader.setVisibility(View.VISIBLE);
            txtWelcomeFeedHeader.setTextColor(YouTubeCardAdapter.COLOR_TEXT_PRIMARY);
            txtWelcomeFeedHeader.setTypeface(null, android.graphics.Typeface.BOLD);
        }

        if (activeYtNavTab == YT_NAV_HOME) {
            boolean personalized = hasPersonalizedHistorySeeds();
            if (!ytHomeLoadedItems.isEmpty()) {
                welcomeFeedItems.addAll(ytHomeLoadedItems);
                if (txtWelcomeFeedHeader != null) {
                    String suffix = !selectedHomeTopicQuery.isEmpty()
                            ? selectedHomeTopicQuery
                            : (personalized ? "Đề xuất theo lịch sử" : "Đề xuất nhạc");
                    txtWelcomeFeedHeader.setText(ytHomeLoading ? ("Đang tải: " + suffix + "...") : ("Gần đây • " + suffix));
                }
            } else if (!playedTrackHistory.isEmpty()) {
                int max = Math.min(18, playedTrackHistory.size());
                for (int i = playedTrackHistory.size() - 1; i >= playedTrackHistory.size() - max; i--) {
                    YouTubeResolver.SearchItem it = playedTrackHistory.get(i);
                    String pub = (it.publishedText != null && !it.publishedText.isEmpty() && !"Đã nghe".equals(it.publishedText))
                            ? it.publishedText : "Đã nghe gần đây";
                    welcomeFeedItems.add(new YouTubeResolver.SearchItem(
                            it.videoId, it.title, it.author, it.durationText, pub, it.channelId, it.viewCountText));
                }
                if (txtWelcomeFeedHeader != null) {
                    txtWelcomeFeedHeader.setText(ytHomeLoading ? "Đang tạo đề xuất theo lịch sử nghe..." : "Gần đây");
                }
            } else {
                for (String kw : searchHistory) {
                    if (welcomeFeedItems.size() >= 6) break;
                    welcomeFeedItems.add(new YouTubeResolver.SearchItem("", kw, "Từ khóa đã tìm", "", ""));
                }
                if (welcomeFeedItems.isEmpty()) {
                    welcomeFeedItems.add(new YouTubeResolver.SearchItem("", "Liên Khúc Nhạc Trẻ Remix TikTok Triệu View", "Gợi ý nhạc", "", ""));
                    welcomeFeedItems.add(new YouTubeResolver.SearchItem("", "Tuyển Tập Nhạc Vàng Bolero Trữ Tình Chọn Lọc", "Gợi ý nhạc", "", ""));
                    welcomeFeedItems.add(new YouTubeResolver.SearchItem("", "Nhạc Lofi Chill Thư Giãn Khi Lái Xe", "Gợi ý nhạc", "", ""));
                    welcomeFeedItems.add(new YouTubeResolver.SearchItem("", "Tuyển Tập Sơn Tùng M-TP Hits", "Gợi ý nhạc", "", ""));
                }
                if (txtWelcomeFeedHeader != null) {
                    txtWelcomeFeedHeader.setText(ytHomeLoading ? "Đang tải đề xuất nhạc..." : "Gần đây • Khám phá");
                }
            }
            if (btnYtActionPrimary != null) {
                btnYtActionPrimary.setVisibility(View.VISIBLE);
                btnYtActionPrimary.setText("↻ Làm mới");
                btnYtActionPrimary.setOnClickListener(v -> loadYouTubeHomeFeed(true));
            }
        } else if (activeYtNavTab == YT_NAV_HISTORY) {
            for (int i = playedTrackHistory.size() - 1; i >= 0; i--) {
                YouTubeResolver.SearchItem it = playedTrackHistory.get(i);
                String pub = (it.publishedText != null && !it.publishedText.isEmpty() && !"Đã nghe".equals(it.publishedText))
                        ? it.publishedText : "Video đã xem";
                welcomeFeedItems.add(new YouTubeResolver.SearchItem(
                        it.videoId, it.title, it.author, it.durationText, pub, it.channelId, it.viewCountText));
            }
            if (txtWelcomeFeedHeader != null) {
                txtWelcomeFeedHeader.setText(welcomeFeedItems.isEmpty()
                        ? "Video đã xem • Chưa có video nào"
                        : "Video đã xem (" + welcomeFeedItems.size() + ")");
            }
            if (!welcomeFeedItems.isEmpty() && btnYtActionPrimary != null) {
                btnYtActionPrimary.setVisibility(View.VISIBLE);
                btnYtActionPrimary.setText("Xóa lịch sử");
                btnYtActionPrimary.setOnClickListener(v -> {
                    playedTrackHistory.clear();
                    recentPlayedVideoIds.clear();
                    savePlayHistoryPrefs();
                    renderWelcomePlayedFeed();
                    updateShowResultsButtonState();
                    Toast.makeText(this, "Đã xóa lịch sử video đã xem", Toast.LENGTH_SHORT).show();
                });
            }
        } else if (activeYtNavTab == YT_NAV_FAVORITES) {
            List<YouTubeResolver.SearchItem> favs = ytLibrary != null ? ytLibrary.getFavorites() : Collections.<YouTubeResolver.SearchItem>emptyList();
            welcomeFeedItems.addAll(favs);
            if (txtWelcomeFeedHeader != null) {
                txtWelcomeFeedHeader.setText(favs.isEmpty()
                        ? "Video yêu thích • Chạm ♡ trên video để thêm"
                        : "Video yêu thích (" + favs.size() + ")");
            }
            if (!favs.isEmpty() && btnYtActionPrimary != null) {
                btnYtActionPrimary.setVisibility(View.VISIBLE);
                btnYtActionPrimary.setText("▶ Phát tất cả");
                btnYtActionPrimary.setOnClickListener(v -> {
                    syncPlaybackQueueFromList(welcomeFeedItems, 0);
                    preferRelatedRadioNext = false;
                    resolveAndPlay(welcomeFeedItems.get(0).videoId, welcomeFeedItems.get(0).title, welcomeFeedItems.get(0).author, 0);
                });
            }
        } else if (activeYtNavTab == YT_NAV_PLAYLISTS) {
            YouTubeLibraryStore.Playlist pl = ytLibrary != null ? ytLibrary.findPlaylistById(selectedPlaylistId) : null;
            if (pl != null) {
                welcomeFeedItems.addAll(pl.items);
                if (txtWelcomeFeedHeader != null) {
                    txtWelcomeFeedHeader.setText(pl.items.isEmpty()
                            ? "Danh sách \"" + pl.name + "\" trống — bấm ⋮ trên video để thêm"
                            : pl.name + " (" + pl.items.size() + " video)");
                }
                if (!pl.items.isEmpty() && btnYtActionSecondary != null) {
                    btnYtActionSecondary.setVisibility(View.VISIBLE);
                    btnYtActionSecondary.setText("▶ Phát tất cả");
                    btnYtActionSecondary.setOnClickListener(v -> {
                        syncPlaybackQueueFromList(welcomeFeedItems, 0);
                        preferRelatedRadioNext = false;
                        resolveAndPlay(welcomeFeedItems.get(0).videoId, welcomeFeedItems.get(0).title, welcomeFeedItems.get(0).author, 0);
                    });
                }
            } else if (txtWelcomeFeedHeader != null) {
                txtWelcomeFeedHeader.setText("Danh sách phát");
            }
            if (btnYtActionPrimary != null) {
                btnYtActionPrimary.setVisibility(View.VISIBLE);
                btnYtActionPrimary.setText("+ Tạo DS mới");
                btnYtActionPrimary.setOnClickListener(v -> showCreatePlaylistDialog(null));
            }
        } else if (activeYtNavTab == YT_NAV_CHANNELS) {
            if (!openChannelName.isEmpty()) {
                welcomeFeedItems.addAll(openChannelVideos);
                if (txtWelcomeFeedHeader != null) {
                    txtWelcomeFeedHeader.setText(ytHomeLoading
                            ? ("Đang tải kênh " + openChannelName + "...")
                            : ("Kênh: " + openChannelName + " (" + openChannelVideos.size() + ")"));
                }
                if (btnYtActionSecondary != null) {
                    btnYtActionSecondary.setVisibility(View.VISIBLE);
                    btnYtActionSecondary.setText("← Kênh");
                    btnYtActionSecondary.setOnClickListener(v -> {
                        openChannelId = "";
                        openChannelName = "";
                        renderWelcomePlayedFeed();
                    });
                }
                if (btnYtActionPrimary != null && ytLibrary != null) {
                    boolean followed = ytLibrary.isChannelFollowed(openChannelId, openChannelName);
                    btnYtActionPrimary.setVisibility(View.VISIBLE);
                    btnYtActionPrimary.setText(followed ? "✓ Đang theo dõi" : "+ Theo dõi kênh");
                    btnYtActionPrimary.setOnClickListener(v -> {
                        String thumbVid = !openChannelVideos.isEmpty() ? openChannelVideos.get(0).videoId : "";
                        boolean nowFollowed = ytLibrary.toggleFollowChannel(openChannelId, openChannelName, thumbVid);
                        renderWelcomePlayedFeed();
                        Toast.makeText(this,
                                nowFollowed ? ("Đã theo dõi kênh " + openChannelName) : ("Đã bỏ theo dõi " + openChannelName),
                                Toast.LENGTH_SHORT).show();
                    });
                }
            } else {
                List<YouTubeLibraryStore.ChannelEntry> chs = ytLibrary != null
                        ? ytLibrary.getChannelsWithFallback(playedTrackHistory)
                        : Collections.<YouTubeLibraryStore.ChannelEntry>emptyList();
                for (YouTubeLibraryStore.ChannelEntry ch : chs) {
                    welcomeFeedItems.add(new YouTubeResolver.SearchItem(
                            ch.thumbVideoId,
                            ch.name,
                            ch.name,
                            ch.followed ? "✓ Theo dõi" : "Mở kênh",
                            YouTubeCardAdapter.CHANNEL_CARD_PREFIX + (ch.followed ? "followed" : "recent"),
                            ch.channelId));
                }
                if (txtWelcomeFeedHeader != null) {
                    txtWelcomeFeedHeader.setText(chs.isEmpty()
                            ? "Truy cập kênh • Xem video hoặc bấm 'Tìm kênh'"
                            : "Kênh đã theo dõi & Gần đây (" + chs.size() + ")");
                }
                if (btnYtActionPrimary != null) {
                    btnYtActionPrimary.setVisibility(View.VISIBLE);
                    btnYtActionPrimary.setText("+ Tìm kênh");
                    btnYtActionPrimary.setOnClickListener(v -> showOpenChannelPromptDialog());
                }
            }
        } else if (activeYtNavTab == YT_NAV_LOCAL) {
            for (LocalMediaRepository.LocalMediaItem m : localMediaItems) {
                welcomeFeedItems.add(new YouTubeResolver.SearchItem(
                        m.uriString,
                        m.title,
                        m.subtitle,
                        m.durationText,
                        m.isVideo ? "VIDEO • Offline" : "NHẠC • Offline"));
            }
            if (txtWelcomeFeedHeader != null) {
                txtWelcomeFeedHeader.setText(welcomeFeedItems.isEmpty()
                        ? "Nhạc & Video trên xe (chưa thấy tệp offline)"
                        : "Nhạc & Video trên xe (" + welcomeFeedItems.size() + ")");
            }
            if (btnYtActionPrimary != null) {
                btnYtActionPrimary.setVisibility(View.VISIBLE);
                btnYtActionPrimary.setText("↻ Quét xe");
                btnYtActionPrimary.setOnClickListener(v -> {
                    if (hasLocalMediaPermission()) loadLocalMediaAsync(true);
                    else requestLocalMediaPermissions();
                });
            }
        }

        if (welcomeFeedAdapter != null) {
            welcomeFeedAdapter.notifyDataSetChanged();
        }
        updateUpNextBannerUi(isAnyPlaying());
        updateYouTubeGridColumnsDeferred();
    }

    private void updateUpNextBannerUi(boolean playing) {
        if (cardYtUpNext == null) return;
        if (hasActiveTrackLoaded()) {
            cardYtUpNext.setVisibility(View.VISIBLE);
            setTextIfChanged(txtUpNextEyebrow, playing ? "Đang phát" : "Tạm dừng");
            setTextIfChanged(txtUpNextTitle, currentTrackTitle != null && !currentTrackTitle.isEmpty()
                    ? currentTrackTitle : "Đang phát nhạc");
            setTextIfChanged(txtUpNextSub, currentTrackSub != null && !currentTrackSub.isEmpty()
                    ? currentTrackSub : "Chạm để mở trình phát");
            if (btnUpNextPlay != null) {
                btnUpNextPlay.setImageDrawable(playing ? iconUpNextPauseDark : iconUpNextPlayDark);
                btnUpNextPlay.setOnClickListener(v -> handleRemoteAction("toggle"));
            }
            cardYtUpNext.setOnClickListener(v -> {
                if (layoutIdleWelcome != null) layoutIdleWelcome.setVisibility(View.GONE);
                updateAudioStageUi();
            });
            return;
        }
        YouTubeResolver.SearchItem firstItem = null;
        int firstIdx = -1;
        for (int i = 0; i < welcomeFeedItems.size(); i++) {
            YouTubeResolver.SearchItem it = welcomeFeedItems.get(i);
            if (it == null) continue;
            String p = it.publishedText != null ? it.publishedText : "";
            if (!p.startsWith(YouTubeCardAdapter.CHANNEL_CARD_PREFIX)) {
                firstItem = it;
                firstIdx = i;
                break;
            }
        }
        if (firstItem == null) {
            cardYtUpNext.setVisibility(View.GONE);
            return;
        }
        final YouTubeResolver.SearchItem target = firstItem;
        final int targetIdx = firstIdx;
        cardYtUpNext.setVisibility(View.VISIBLE);
        setTextIfChanged(txtUpNextEyebrow, "Tiếp theo");
        setTextIfChanged(txtUpNextTitle, target.title);
        if (txtUpNextSub != null) {
            String ch = YouTubeLibraryStore.sanitizeChannelName(target.author);
            String dur = target.durationText != null ? target.durationText : "";
            String sub = (!ch.isEmpty() && !dur.isEmpty()) ? (ch + "  ·  " + dur)
                    : (!ch.isEmpty() ? ch : (!dur.isEmpty() ? dur : "Gợi ý phát ngay"));
            setTextIfChanged(txtUpNextSub, sub);
        }
        if (btnUpNextPlay != null) {
            btnUpNextPlay.setImageDrawable(iconUpNextPlayDark);
            btnUpNextPlay.setOnClickListener(v -> sharedYtCardListener.onCardClicked(target, targetIdx));
        }
        cardYtUpNext.setOnClickListener(v -> sharedYtCardListener.onCardClicked(target, targetIdx));
    }

    private void syncPlaybackQueueFromList(List<YouTubeResolver.SearchItem> source, int startIdx) {
        if (source == null || source.isEmpty()) return;
        List<YouTubeResolver.SearchItem> playable = new ArrayList<>();
        int mappedIdx = 0;
        for (int i = 0; i < source.size(); i++) {
            YouTubeResolver.SearchItem it = source.get(i);
            if (it == null) continue;
            String vid = YouTubeResolver.extractVideoId(it.videoId);
            String pub = it.publishedText != null ? it.publishedText : "";
            if (vid != null && !vid.isEmpty() && !pub.startsWith(YouTubeCardAdapter.CHANNEL_CARD_PREFIX)) {
                if (i == startIdx) mappedIdx = playable.size();
                playable.add(it);
            }
        }
        if (!playable.isEmpty()) {
            currentResults.clear();
            currentResults.addAll(playable);
            currentPlayIndex = Math.max(0, Math.min(playable.size() - 1, mappedIdx));
            updateShowResultsButtonState();
        }
    }

    private void playLocalItemByUriOrTitle(YouTubeResolver.SearchItem item) {
        if (item == null || localMediaItems.isEmpty()) return;
        for (int i = 0; i < localMediaItems.size(); i++) {
            LocalMediaRepository.LocalMediaItem lm = localMediaItems.get(i);
            if ((item.videoId != null && item.videoId.equals(lm.uriString))
                    || (item.title != null && item.title.equals(lm.title))) {
                playLocalMediaItem(i, localMediaItems);
                return;
            }
        }
    }

    private void showYouTubeCardActionsDialog(final YouTubeResolver.SearchItem item) {
        if (item == null || isFinishing()) return;
        String pub = item.publishedText != null ? item.publishedText : "";
        if (pub.startsWith(YouTubeCardAdapter.CHANNEL_CARD_PREFIX) && ytLibrary != null) {
            final boolean followed = ytLibrary.isChannelFollowed(item.channelId, item.author);
            showDarkChoiceDialog(item.author,
                    new String[]{"Mở tất cả video của kênh", followed ? "Bỏ theo dõi kênh" : "Theo dõi kênh"},
                    -1, idx -> {
                        if (idx == 0) {
                            openYouTubeChannel(item.channelId, item.author);
                        } else if (idx == 1) {
                            ytLibrary.toggleFollowChannel(item.channelId, item.author, item.videoId);
                            renderWelcomePlayedFeed();
                        }
                    });
            return;
        }
        final boolean isFav = ytLibrary != null && ytLibrary.isFavorite(item.videoId);
        final String channelName = YouTubeLibraryStore.sanitizeChannelName(item.author);
        final boolean viewingPlaylist = layoutIdleWelcome != null && layoutIdleWelcome.getVisibility() == View.VISIBLE
                && activeYtNavTab == YT_NAV_PLAYLISTS && !selectedPlaylistId.isEmpty();

        List<String> opts = new ArrayList<>();
        final int playIdx = 0;
        opts.add("▶ Phát video / nhạc này");
        final int dlIdx = opts.size();
        opts.add("↓ Tải nhạc về USB");
        final int favIdx = opts.size();
        opts.add(isFav ? "♥ Bỏ khỏi Video yêu thích" : "♡ Thêm vào Video yêu thích");
        final int plIdx = opts.size();
        opts.add("≡+ Thêm vào Danh sách phát...");
        final int chIdx = !channelName.isEmpty() ? opts.size() : -1;
        if (chIdx >= 0) {
            opts.add("📺 Truy cập kênh: " + channelName);
        }
        final int rmIdx = viewingPlaylist ? opts.size() : -1;
        if (rmIdx >= 0) {
            opts.add("🗑 Xóa khỏi danh sách phát này");
        }
        showDarkChoiceDialog(item.title, opts.toArray(new String[0]), -1, idx -> {
            if (idx == playIdx) {
                resolveAndPlay(item.videoId, item.title, item.author, currentResults.indexOf(item));
            } else if (idx == dlIdx) {
                downloadYouTubeItemToUsb(item);
            } else if (idx == favIdx) {
                sharedYtCardListener.onFavoriteToggled(item);
            } else if (idx == plIdx) {
                showAddToPlaylistDialog(item);
            } else if (idx == chIdx) {
                openYouTubeChannel(item.channelId, channelName);
            } else if (idx == rmIdx && ytLibrary != null) {
                ytLibrary.removeFromPlaylist(selectedPlaylistId, item.videoId);
                renderWelcomeSearchChips();
                Toast.makeText(this, "Đã xóa khỏi danh sách phát", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showAddToPlaylistDialog(final YouTubeResolver.SearchItem item) {
        if (ytLibrary == null || item == null) return;
        final List<YouTubeLibraryStore.Playlist> pls = ytLibrary.getPlaylists();
        String[] labels = new String[pls.size() + 1];
        for (int i = 0; i < pls.size(); i++) {
            labels[i] = pls.get(i).name + " (" + pls.get(i).items.size() + " video)";
        }
        labels[pls.size()] = "+ Tạo danh sách phát mới...";
        showDarkChoiceDialog("Thêm vào Danh sách phát", labels, -1, idx -> {
            if (idx == pls.size()) {
                showCreatePlaylistDialog(item);
            } else if (idx >= 0 && idx < pls.size()) {
                YouTubeLibraryStore.Playlist target = pls.get(idx);
                ytLibrary.addToPlaylist(target.id, item);
                if (activeYtNavTab == YT_NAV_PLAYLISTS) renderWelcomeSearchChips();
                Toast.makeText(this, "Đã thêm vào \"" + target.name + "\"", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showCreatePlaylistDialog(final YouTubeResolver.SearchItem pendingItem) {
        if (isFinishing() || ytLibrary == null) return;
        showNamePrompt("Tạo danh sách phát mới", "Tên danh sách, ví dụ: Bolero, Remix...", "Tạo", name -> {
            YouTubeLibraryStore.Playlist created = ytLibrary.createPlaylist(name);
            if (created == null) return;
            selectedPlaylistId = created.id;
            if (pendingItem != null) {
                ytLibrary.addToPlaylist(created.id, pendingItem);
            }
            if (activeYtNavTab == YT_NAV_PLAYLISTS) {
                renderWelcomeSearchChips();
            }
            Toast.makeText(this, "Đã tạo \"" + created.name + "\"", Toast.LENGTH_SHORT).show();
        });
    }

    private void showOpenChannelPromptDialog() {
        if (isFinishing()) return;
        showNamePrompt("Truy cập kênh YouTube", "Tên kênh (gõ không dấu cũng tìm được)", "Mở kênh",
                name -> openYouTubeChannel("", name));
    }

    private interface NameListener {
        void onNamed(String name);
    }

    /** Hỏi một cái tên. Bấm nút khi chưa gõ gì thì hộp thoại vẫn mở để gõ tiếp. */
    private void showNamePrompt(String title, String hint, String actionLabel, final NameListener listener) {
        TypingDialog.Card card = new TypingDialog.Card(this, title, null);
        final EditText input = card.addInput(hint, null);
        final TypingDialog dialog = new TypingDialog(this, card.view(), false);
        Runnable submit = () -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) return;
            dialog.dismiss();
            listener.onNamed(name);
        };
        card.addButton("Hủy", false, dialog::dismiss);
        card.addButton(actionLabel, true, submit);
        dialog.addInput(input, OneSideKeyboardHelper.Purpose.text(hint, "Xong"), submit);
        dialog.setOnDismissListener(d -> enableImmersiveMode());
        dialog.typeInto(input);
        dialog.show();
    }

    private void toggleActiveTrackFavorite() {
        if (ytLibrary == null) return;
        String vid = YouTubeResolver.extractVideoId(activeWebVideoId);
        if (vid == null || vid.isEmpty()) {
            Toast.makeText(this, "Chưa phát video YouTube để yêu thích", Toast.LENGTH_SHORT).show();
            return;
        }
        String chId = findKnownChannelIdForVideo(vid);
        boolean added = ytLibrary.toggleFavorite(new YouTubeResolver.SearchItem(
                vid, currentTrackTitle, currentTrackSub, "", "Đã thích", chId));
        if (welcomeFeedAdapter != null) welcomeFeedAdapter.notifyDataSetChanged();
        if (searchAdapter != null) searchAdapter.notifyDataSetChanged();
        updateAudioStageUi();
        Toast.makeText(this, added ? "Đã lưu vào Video yêu thích" : "Đã bỏ khỏi Video yêu thích", Toast.LENGTH_SHORT).show();
    }

    private void openActiveTrackChannel() {
        returnToAudioStageOnChannelBack = true;
        String vid = YouTubeResolver.extractVideoId(activeWebVideoId);
        String chId = vid != null ? findKnownChannelIdForVideo(vid) : "";
        String author = YouTubeLibraryStore.sanitizeChannelName(currentTrackSub);
        if (author.isEmpty() && currentPlayIndex >= 0 && currentPlayIndex < currentResults.size()) {
            YouTubeResolver.SearchItem cur = currentResults.get(currentPlayIndex);
            author = YouTubeLibraryStore.sanitizeChannelName(cur.author);
            if (chId.isEmpty()) chId = cur.channelId;
        }
        if (author.isEmpty() && chId.isEmpty()) {
            returnToYouTubeHub(YT_NAV_CHANNELS);
            return;
        }
        openYouTubeChannel(chId, author);
    }

    private void downloadActiveYouTubeTrackToUsb() {
        if (playingLocalPlaylist) {
            Toast.makeText(this, "Bài này đang phát từ bộ nhớ/USB trên xe", Toast.LENGTH_SHORT).show();
            return;
        }
        String vid = YouTubeResolver.extractVideoId(activeWebVideoId);
        if (vid == null || vid.isEmpty()) {
            Toast.makeText(this, "Hãy chọn hoặc phát 1 bài YouTube để tải về USB", Toast.LENGTH_SHORT).show();
            return;
        }
        String chId = findKnownChannelIdForVideo(vid);
        downloadYouTubeItemToUsb(new YouTubeResolver.SearchItem(
                vid, currentTrackTitle, currentTrackSub, "", "", chId));
    }

    private void downloadYouTubeItemToUsb(final YouTubeResolver.SearchItem item) {
        downloadYouTubeItemToUsb(item, true);
    }

    private void downloadYouTubeItemToUsb(final YouTubeResolver.SearchItem item, boolean allowPermissionPrompt) {
        if (item == null || ytResolver == null || isFinishing()) return;
        if (allowPermissionPrompt
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingUsbDownloadItem = item;
            requestLocalMediaPermissions();
            return;
        }

        final String hintTitle = (item.title != null && !item.title.trim().isEmpty())
                ? item.title.trim()
                : "Nhạc YouTube";
        Toast.makeText(this, "Đang kiểm tra USB để tải: " + hintTitle, Toast.LENGTH_SHORT).show();

        CarThreads.start("usb-find", CarThreads.WAITED_FOR, () -> {
            final UsbStorageHelper.SaveLocation usbLoc =
                    UsbStorageHelper.findWritableUsbSaveLocation(getApplicationContext());
            mainHandler.post(() -> {
                if (isFinishing()) return;
                if (usbLoc != null) {
                    executeYouTubeDownloadToLocation(item, usbLoc);
                } else {
                    promptUsbMissingForDownload(item);
                }
            });
        });
    }

    private void promptUsbMissingForDownload(final YouTubeResolver.SearchItem item) {
        if (isFinishing()) return;
        String usbSummary = UsbStorageHelper.describeDetectedUsbRoots();
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Chưa thấy USB để lưu nhạc")
                .setMessage(usbSummary
                        + "\n\nVui lòng cắm USB vào đầu xe rồi bấm \"Thử tìm USB\", hoặc lưu tạm vào Bộ nhớ trong của xe (Music/"
                        + UsbStorageHelper.INTERNAL_MUSIC_FOLDER + ").")
                .setPositiveButton("Lưu bộ nhớ xe", (d, w) -> CarThreads.start("usb-find", CarThreads.WAITED_FOR, () -> {
                    final UsbStorageHelper.SaveLocation internalLoc =
                            UsbStorageHelper.findInternalMusicSaveLocation(getApplicationContext());
                    mainHandler.post(() -> {
                        if (isFinishing()) return;
                        if (internalLoc != null) {
                            executeYouTubeDownloadToLocation(item, internalLoc);
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "Không thể ghi vào bộ nhớ xe, hãy kiểm tra quyền bộ nhớ",
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }))
                .setNeutralButton("Thử tìm USB", (d, w) -> {
                    rescanStorageNow();
                    mainHandler.postDelayed(() -> downloadYouTubeItemToUsb(item, false), 500L);
                })
                .setNegativeButton("Hủy", null)
                .create();
        dialog.setOnDismissListener(d -> enableImmersiveMode());
        dialog.show();
    }

    private void executeYouTubeDownloadToLocation(
            final YouTubeResolver.SearchItem item,
            final UsbStorageHelper.SaveLocation destination) {
        if (ytResolver == null || item == null || destination == null) return;
        if (ytDownloadInProgress) {
            Toast.makeText(this,
                    "Đã xếp vào hàng đợi tải về " + destination.displayLabel + ": " + item.title,
                    Toast.LENGTH_SHORT).show();
        }
        ytResolver.downloadAudioToStorage(
                item.videoId,
                item.title,
                item.author,
                destination,
                new YouTubeResolver.DownloadCallback() {
                    @Override
                    public void onStarted(String title) {
                        if (isFinishing()) return;
                        ytDownloadInProgress = true;
                        ytDownloadPercent = 0;
                        ytDownloadTitle = title != null ? title : "";
                        updateDownloadButtonsUi();
                        Toast.makeText(MainActivity.this,
                                "Đang tải về " + destination.displayLabel + ": " + ytDownloadTitle,
                                Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                        if (isFinishing()) return;
                        ytDownloadPercent = percent;
                        updateDownloadButtonsUi();
                    }

                    @Override
                    public void onSuccess(java.io.File savedFile, String title, UsbStorageHelper.SaveLocation location) {
                        if (isFinishing()) return;
                        ytDownloadInProgress = false;
                        ytDownloadPercent = -1;
                        ytDownloadTitle = "";
                        updateDownloadButtonsUi();
                        loadLocalMediaAsync(true);
                        String locLabel = location != null ? location.displayLabel : "USB";
                        Toast.makeText(MainActivity.this,
                                "Đã lưu vào " + locLabel + ": " + savedFile.getName(),
                                Toast.LENGTH_LONG).show();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing()) return;
                        ytDownloadInProgress = false;
                        ytDownloadPercent = -1;
                        ytDownloadTitle = "";
                        updateDownloadButtonsUi();
                        Toast.makeText(MainActivity.this,
                                message != null ? message : "Tải nhạc YouTube thất bại",
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void updateDownloadButtonsUi() {
        boolean hasActiveYtTrack = !playingLocalPlaylist
                && YouTubeResolver.extractVideoId(activeWebVideoId) != null;
        if (btnYtDownloadUsb != null) {
            btnYtDownloadUsb.setVisibility((hasActiveYtTrack || ytDownloadInProgress) ? View.VISIBLE : View.GONE);
            btnYtDownloadUsb.setImageDrawable(ytDownloadInProgress ? iconTopDownloadBusy : iconTopDownloadIdle);
        }
        if (btnAudioDownloadUsb != null) {
            btnAudioDownloadUsb.setVisibility(playingLocalPlaylist ? View.GONE : View.VISIBLE);
            btnAudioDownloadUsb.setImageDrawable(ytDownloadInProgress ? iconStageDownloadBusy : iconStageDownloadIdle);
        }
        if (layoutAudioStage != null && layoutAudioStage.getVisibility() == View.VISIBLE && txtAudioStageSub != null && ytDownloadInProgress) {
            String artist = (currentTrackSub != null && !currentTrackSub.isEmpty()) ? currentTrackSub : "Nhạc";
            String state = ytDownloadPercent >= 0 ? ("Đang lưu USB " + ytDownloadPercent + "%") : "Đang lưu USB...";
            setTextIfChanged(txtAudioStageSub, artist + " • " + state);
        }
    }

    private String findKnownChannelIdForVideo(String vid) {
        if (vid == null || vid.isEmpty()) return "";
        for (YouTubeResolver.SearchItem it : currentResults) {
            if (vid.equals(it.videoId) && !it.channelId.isEmpty()) return it.channelId;
        }
        for (YouTubeResolver.SearchItem it : ytHomeLoadedItems) {
            if (vid.equals(it.videoId) && !it.channelId.isEmpty()) return it.channelId;
        }
        for (YouTubeResolver.SearchItem it : playedTrackHistory) {
            if (vid.equals(it.videoId) && !it.channelId.isEmpty()) return it.channelId;
        }
        return "";
    }

    private void updateShowResultsButtonState() {
        refreshYtHistoryJsonCache();
        if (btnShowResults == null) return;
        boolean hasAny = !currentResults.isEmpty() || !playedTrackHistory.isEmpty()
                || !searchHistory.isEmpty() || !localMediaItems.isEmpty();
        btnShowResults.setVisibility(hasAny ? View.VISIBLE : View.GONE);
    }

    private boolean hasLocalMediaPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void requestLocalMediaPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(new String[]{
                    Manifest.permission.READ_MEDIA_AUDIO,
                    Manifest.permission.READ_MEDIA_VIDEO
            }, REQ_STORAGE_PERM);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                requestPermissions(new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                }, REQ_STORAGE_PERM);
            } else {
                requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_STORAGE_PERM);
            }
        }
    }

    private void openLocalMediaBrowser() {
        if (isShowingAppGrid) showAppGridPage(false);
        if (isRouteExpanded && !dualAppMode) setRouteExpanded(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasLocalMediaPermission()) {
            requestLocalMediaPermissions();
            return;
        }
        showYouTubeHistoryPanel(HISTORY_TAB_LOCAL);
        loadLocalMediaAsync(true);
    }

    private void loadLocalMediaAsync(final boolean openOrRefresh) {
        if (localMediaScanning) return;
        localMediaScanning = true;
        CarThreads.start("media-scan", CarThreads.CAN_WAIT, () -> {
            final List<LocalMediaRepository.LocalMediaItem> scanned =
                    LocalMediaRepository.scanDownloadedMedia(getApplicationContext());
            mainHandler.post(() -> {
                localMediaScanning = false;
                localMediaScannedOnce = true;
                localMediaItems.clear();
                localMediaItems.addAll(scanned);
                updateShowResultsButtonState();
                if (activeYtNavTab == YT_NAV_LOCAL && layoutIdleWelcome != null && layoutIdleWelcome.getVisibility() == View.VISIBLE) {
                    renderWelcomePlayedFeed();
                }
                if (openOrRefresh && layoutSearchResults != null
                        && layoutSearchResults.getVisibility() == View.VISIBLE
                        && activeSearchPanelTab == HISTORY_TAB_LOCAL) {
                    refreshSearchPanelList();
                } else if (btnTabLocal != null) {
                    btnTabLocal.setText("Trên xe" + (localMediaItems.isEmpty() ? "" : (" (" + localMediaItems.size() + ")")));
                }
            });
        });
    }

    private void showYouTubeHistoryPanel(int tabIndex) {
        if (isShowingAppGrid) showAppGridPage(false);
        if (isRouteExpanded && !dualAppMode) setRouteExpanded(false);
        hideYtSuggestPanel();
        activeSearchPanelTab = tabIndex;
        if (layoutIdleWelcome != null) {
            layoutIdleWelcome.setVisibility(View.GONE);
        }
        if (layoutAudioStage != null) {
            layoutAudioStage.setVisibility(View.GONE);
        }
        if (vinylAudioStage != null) {
            vinylAudioStage.setPlaying(false);
        }
        if (vinylRightSolo != null) {
            vinylRightSolo.setPlaying(false);
        }
        if (playerView != null) {
            playerView.hideController();
            playerView.setVisibility(View.GONE);
        }
        if (playerViewTexture != null) {
            playerViewTexture.hideController();
            playerViewTexture.setVisibility(View.GONE);
        }
        if (youtubeWebView != null) {
            youtubeWebView.setVisibility(View.GONE);
        }
        refreshSearchPanelList();
        if (layoutSearchResults != null) {
            layoutSearchResults.setVisibility(View.VISIBLE);
        }
        updateYouTubeGridColumnsDeferred();
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void refreshSearchPanelList() {
        visibleListItems.clear();
        if (activeSearchPanelTab == HISTORY_TAB_PLAYED) {
            for (int i = playedTrackHistory.size() - 1; i >= 0; i--) {
                YouTubeResolver.SearchItem it = playedTrackHistory.get(i);
                String pub = (it.publishedText != null && !it.publishedText.isEmpty()) ? it.publishedText : "Đã nghe";
                visibleListItems.add(new YouTubeResolver.SearchItem(
                        it.videoId, it.title, it.author, it.durationText, pub, it.channelId, it.viewCountText));
            }
            if (txtResultsHeader != null) {
                txtResultsHeader.setText(visibleListItems.isEmpty()
                        ? "Đã nghe • Chưa có lịch sử"
                        : "Đã nghe (" + visibleListItems.size() + ")");
            }
        } else if (activeSearchPanelTab == HISTORY_TAB_SEARCHES) {
            for (String kw : searchHistory) {
                visibleListItems.add(new YouTubeResolver.SearchItem(
                        "", kw, "Từ khóa đã tìm", "", "Chạm để tìm lại"));
            }
            if (txtResultsHeader != null) {
                txtResultsHeader.setText(visibleListItems.isEmpty()
                        ? "Đã tìm • Chưa có lịch sử"
                        : "Đã tìm (" + visibleListItems.size() + ")");
            }
        } else if (activeSearchPanelTab == HISTORY_TAB_LOCAL) {
            for (LocalMediaRepository.LocalMediaItem m : localMediaItems) {
                visibleListItems.add(new YouTubeResolver.SearchItem(
                        m.uriString,
                        m.title,
                        m.subtitle,
                        m.durationText,
                        m.isVideo ? "VIDEO • Offline" : "NHẠC • Offline"));
            }
            if (txtResultsHeader != null) {
                if (!hasLocalMediaPermission()) {
                    txtResultsHeader.setText("Trên xe • Chạm lại để cấp quyền bộ nhớ");
                } else if (localMediaScanning && !localMediaScannedOnce) {
                    txtResultsHeader.setText("Trên xe • Đang quét nhạc & video...");
                } else if (visibleListItems.isEmpty()) {
                    txtResultsHeader.setText("Trên xe • Chưa thấy tệp offline");
                } else {
                    txtResultsHeader.setText("Trên xe (" + visibleListItems.size() + ")");
                }
            }
        } else {
            visibleListItems.addAll(currentResults);
            if (txtResultsHeader != null) {
                txtResultsHeader.setText(visibleListItems.isEmpty()
                        ? "Kết quả • Nhập tên bài để tìm"
                        : "Kết quả (" + visibleListItems.size() + ")");
            }
        }
        if (txtResultsHeader != null) {
            txtResultsHeader.setVisibility(View.VISIBLE);
            txtResultsHeader.setTextColor(YouTubeCardAdapter.COLOR_TEXT_PRIMARY);
            txtResultsHeader.setTypeface(null, android.graphics.Typeface.BOLD);
            txtResultsHeader.setBackgroundColor(0xFF111214);
        }
        if (searchAdapter != null) {
            searchAdapter.notifyDataSetChanged();
        }
        if (btnTabResults != null) {
            boolean act = activeSearchPanelTab == HISTORY_TAB_RESULTS;
            btnTabResults.setBackgroundDrawable(act
                    ? CockpitThemeEngine.makeRoundedRect(this, YouTubeCardAdapter.COLOR_SC_ORANGE, 0, 14)
                    : CockpitThemeEngine.makeInteractiveRect(this, YouTubeCardAdapter.COLOR_PILL_BG,
                    YouTubeCardAdapter.COLOR_PILL_PRESSED, YouTubeCardAdapter.COLOR_PILL_STROKE, 14));
            btnTabResults.setTextColor(act ? 0xFFFFFFFF : 0xFFD1D5DB);
            btnTabResults.setText("Kết quả" + (currentResults.isEmpty() ? "" : (" (" + currentResults.size() + ")")));
        }
        if (btnTabPlayed != null) {
            boolean act = activeSearchPanelTab == HISTORY_TAB_PLAYED;
            btnTabPlayed.setBackgroundDrawable(act
                    ? CockpitThemeEngine.makeRoundedRect(this, YouTubeCardAdapter.COLOR_SC_ORANGE, 0, 14)
                    : CockpitThemeEngine.makeInteractiveRect(this, YouTubeCardAdapter.COLOR_PILL_BG,
                    YouTubeCardAdapter.COLOR_PILL_PRESSED, YouTubeCardAdapter.COLOR_PILL_STROKE, 14));
            btnTabPlayed.setTextColor(act ? 0xFFFFFFFF : 0xFFD1D5DB);
            btnTabPlayed.setText("Đã nghe" + (playedTrackHistory.isEmpty() ? "" : (" (" + playedTrackHistory.size() + ")")));
        }
        if (btnTabSearches != null) {
            boolean act = activeSearchPanelTab == HISTORY_TAB_SEARCHES;
            btnTabSearches.setBackgroundDrawable(act
                    ? CockpitThemeEngine.makeRoundedRect(this, YouTubeCardAdapter.COLOR_SC_ORANGE, 0, 14)
                    : CockpitThemeEngine.makeInteractiveRect(this, YouTubeCardAdapter.COLOR_PILL_BG,
                    YouTubeCardAdapter.COLOR_PILL_PRESSED, YouTubeCardAdapter.COLOR_PILL_STROKE, 14));
            btnTabSearches.setTextColor(act ? 0xFFFFFFFF : 0xFFD1D5DB);
            btnTabSearches.setText("Đã tìm" + (searchHistory.isEmpty() ? "" : (" (" + searchHistory.size() + ")")));
        }
        if (btnTabLocal != null) {
            boolean act = activeSearchPanelTab == HISTORY_TAB_LOCAL;
            btnTabLocal.setBackgroundDrawable(act
                    ? CockpitThemeEngine.makeRoundedRect(this, YouTubeCardAdapter.COLOR_SC_ORANGE, 0, 14)
                    : CockpitThemeEngine.makeInteractiveRect(this, YouTubeCardAdapter.COLOR_PILL_BG,
                    YouTubeCardAdapter.COLOR_PILL_PRESSED, YouTubeCardAdapter.COLOR_PILL_STROKE, 14));
            btnTabLocal.setTextColor(act ? 0xFFFFFFFF : 0xFF54D0A6);
            btnTabLocal.setText("Trên xe" + (localMediaItems.isEmpty() ? "" : (" (" + localMediaItems.size() + ")")));
        }
        if (btnClearHistory != null) {
            boolean canClear = (activeSearchPanelTab == HISTORY_TAB_PLAYED && !playedTrackHistory.isEmpty())
                    || (activeSearchPanelTab == HISTORY_TAB_SEARCHES && !searchHistory.isEmpty());
            btnClearHistory.setVisibility(canClear ? View.VISIBLE : View.GONE);
        }
        if (btnBackToAudioStage != null) {
            btnBackToAudioStage.setVisibility(hasActiveTrackLoaded() ? View.VISIBLE : View.GONE);
        }
    }

    private boolean hasActiveTrackLoaded() {
        return currentStreamResult != null
                || (webEngineActive && activeWebVideoId != null && !activeWebVideoId.isEmpty())
                || isAnyPlaying();
    }

    private void hideSearchPanelSafely() {
        if (layoutSearchResults != null) {
            layoutSearchResults.setVisibility(View.GONE);
        }
        if (hasActiveTrackLoaded()) {
            if (layoutIdleWelcome != null) {
                layoutIdleWelcome.setVisibility(View.GONE);
            }
            updateAudioStageUi();
        } else {
            if (layoutIdleWelcome != null) {
                layoutIdleWelcome.setVisibility(View.VISIBLE);
            }
            if (layoutAudioStage != null) {
                layoutAudioStage.setVisibility(View.GONE);
            }
        }
        updateYouTubeGridColumnsDeferred();
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void clearActiveHistoryTab() {
        if (activeSearchPanelTab == HISTORY_TAB_PLAYED) {
            playedTrackHistory.clear();
            recentPlayedVideoIds.clear();
            ytHomeFeedDirty = true;
            savePlayHistoryPrefs();
            renderWelcomePlayedFeed();
            Toast.makeText(this, "Đã xóa lịch sử đã nghe", Toast.LENGTH_SHORT).show();
        } else if (activeSearchPanelTab == HISTORY_TAB_SEARCHES) {
            searchHistory.clear();
            ytHomeFeedDirty = true;
            saveSearchHistoryPrefs();
            renderWelcomeSearchChips();
            Toast.makeText(this, "Đã xóa lịch sử tìm kiếm", Toast.LENGTH_SHORT).show();
        }
        updateShowResultsButtonState();
        refreshSearchPanelList();
    }

    private void toggleSearchResultsPanel() {
        if (isShowingAppGrid) {
            showAppGridPage(false);
        }
        if (isRouteExpanded && !dualAppMode) {
            setRouteExpanded(false);
        }
        hideYtSuggestPanel();
        if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE) {
            hideSearchPanelSafely();
        } else if (playingLocalPlaylist && !localMediaItems.isEmpty()) {
            showYouTubeHistoryPanel(HISTORY_TAB_LOCAL);
        } else if (!currentResults.isEmpty()) {
            showYouTubeHistoryPanel(HISTORY_TAB_RESULTS);
        } else if (!playedTrackHistory.isEmpty()) {
            showYouTubeHistoryPanel(HISTORY_TAB_PLAYED);
        } else if (!searchHistory.isEmpty()) {
            showYouTubeHistoryPanel(HISTORY_TAB_SEARCHES);
        } else {
            focusSearchInput();
        }
    }

    private void focusSearchInput() {
        if (isShowingAppGrid) showAppGridPage(false);
        if (isRouteExpanded && !dualAppMode) setRouteExpanded(false);
        if (isFullscreen) setFullscreen(false);
        showOneSideKeyboard();
    }

    private void setupPresetButtons() {
        findViewById(R.id.btnPresetVpop).setOnClickListener(v -> quickPlayKeyword("nhac tre moi nhat 2026"));
        findViewById(R.id.btnPresetRemix).setOnClickListener(v -> quickPlayKeyword("nhac remix tiktok moi nhat"));
        findViewById(R.id.btnPresetChill).setOnClickListener(v -> quickPlayKeyword("nhac chill lofi viet"));
        findViewById(R.id.btnPresetBolero).setOnClickListener(v -> quickPlayKeyword("nhac bolero hay nhat"));
    }

    private void setupTransportControls() {
        bindTransportRow(btnDashPrev, btnDashRew, btnDashPlayPause, btnDashFwd, btnDashNext);
        bindTransportRow(btnStagePrev, btnStageRew, btnStagePlayPause, btnStageFwd, btnStageNext);
        bindTransportRow(btnMapMusicPrev, null, btnMapMusicPlayPause, null, btnMapMusicNext);
        bindSeekBarScrubListener(progressNowPlaying);
        bindSeekBarScrubListener(progressAudioStage);
        bindSeekBarScrubListener(progressMapMusicBar);
        View.OnClickListener explainNotice = v -> {
            if (!playbackNotice.isEmpty() && !isAnyPlaying()) showDiagnostics();
        };
        txtVideoStatus.setOnClickListener(explainNotice);
        if (txtAudioStageSub != null) txtAudioStageSub.setOnClickListener(explainNotice);
        View.OnClickListener returnToMusicClick = v -> {
            if (dualAppMode) {
                landOnMusicAfterMapCollapse();
            } else {
                setRouteExpanded(false);
            }
        };
        if (txtMapNowTitle != null) {
            txtMapNowTitle.setOnClickListener(returnToMusicClick);
        }
        if (imgMapMusicCover != null) {
            imgMapMusicCover.setOnClickListener(returnToMusicClick);
        }
    }

    private void bindTransportRow(View prev, View rew, View playPause, View fwd, View next) {
        if (prev != null) prev.setOnClickListener(v -> handleRemoteAction("prev"));
        if (rew != null) {
            rew.setOnClickListener(v -> {
                seekActivePlaybackBy(-15000L);
                showSeekBadge("↺ -15s");
            });
        }
        if (playPause != null) playPause.setOnClickListener(v -> handleRemoteAction("toggle"));
        if (fwd != null) {
            fwd.setOnClickListener(v -> {
                seekActivePlaybackBy(15000L);
                showSeekBadge("+15s ↻");
            });
        }
        if (next != null) next.setOnClickListener(v -> handleRemoteAction("next"));
    }

    private void bindSeekBarScrubListener(SeekBar sb) {
        if (sb == null) return;
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    long dur = getActiveDurationMs();
                    if (dur > 0L) {
                        String preview = formatDurationMs((dur * progress) / 1000L);
                        if (txtTimeCur != null) txtTimeCur.setText(preview);
                        setTickingText(txtStageTimeCur, preview);
                        if (txtMapMusicTime != null) {
                            setTickingText(txtMapMusicTime, preview + " / " + formatDurationMs(dur));
                        }
                    }
                    if (seekBar != progressNowPlaying && progressNowPlaying != null) {
                        progressNowPlaying.setProgress(progress);
                    }
                    if (seekBar != progressAudioStage && progressAudioStage != null) {
                        progressAudioStage.setProgress(progress);
                    }
                    if (seekBar != progressMapMusicBar && progressMapMusicBar != null) {
                        progressMapMusicBar.setProgress(progress);
                    }
                    if (waveNowPlaying != null) {
                        waveNowPlaying.setProgressPermille(progress);
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                if (seekBar == progressMapMusicBar) {
                    isUserSeekingMapMusic = true;
                } else {
                    isUserSeekingNowPlaying = true;
                }
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (seekBar == progressMapMusicBar) {
                    isUserSeekingMapMusic = false;
                } else {
                    isUserSeekingNowPlaying = false;
                }
                long dur = getActiveDurationMs();
                if (dur > 0L) {
                    long target = (dur * seekBar.getProgress()) / 1000L;
                    seekActivePlaybackToMs(target);
                    showSeekBadge("⏩ " + formatDurationMs(target));
                }
            }
        });
    }

    private void setupRemoteSheet() {
        findViewById(R.id.btnRemoteCard).setOnClickListener(v -> showRemoteSheet());
        layoutRemoteSheet.setOnClickListener(v -> hideRemoteSheet());
        findViewById(R.id.btnSheetClose).setOnClickListener(v -> hideRemoteSheet());
        View btnSheetCloseTop = findViewById(R.id.btnSheetCloseTop);
        if (btnSheetCloseTop != null) {
            btnSheetCloseTop.setOnClickListener(v -> hideRemoteSheet());
        }
        findViewById(R.id.btnSheetOpenWifi).setOnClickListener(v -> {
            if (activeRemoteMode == 1) {
                CarHotspotHelper.openSystemTetherSettings(this);
            } else {
                hideRemoteSheet();
                openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi");
            }
        });
        if (btnSheetMirrorApp != null) {
            btnSheetMirrorApp.setOnClickListener(v -> launchInstalledMirrorApp());
        }
        if (btnSheetSwitchIp != null) {
            btnSheetSwitchIp.setOnClickListener(v -> {
                if (activeRemoteMode == 1) {
                    hotspotShowWebQr = !hotspotShowWebQr;
                    renderRemoteSheetContent(false);
                } else {
                    selectedRemoteIpIndex++;
                    renderRemoteSheetContent(true);
                }
            });
        }
        if (btnSheetEditHotspot != null) {
            btnSheetEditHotspot.setOnClickListener(v -> {
                if (carHotspotHelper != null) {
                    RemoteSheetHelper.showHotspotConfigDialog(
                            this, carHotspotHelper, () -> renderRemoteSheetContent(true));
                }
            });
        }
        if (btnSheetRefreshIp != null) {
            btnSheetRefreshIp.setOnClickListener(v -> {
                renderRemoteSheetContent(true);
                Toast.makeText(this, "Đã cập nhật mã QR kết nối iPhone", Toast.LENGTH_SHORT).show();
            });
        }
        if (btnSheetModeWifi != null) btnSheetModeWifi.setOnClickListener(v -> switchRemoteMode(0));
        if (btnSheetModeHotspot != null) btnSheetModeHotspot.setOnClickListener(v -> switchRemoteMode(1));
        if (btnSheetModeAction != null) {
            btnSheetModeAction.setOnClickListener(v -> handleRemoteModePrimaryAction());
        }
    }

    private void switchRemoteMode(int mode) {
        activeRemoteMode = Math.max(0, Math.min(1, mode));
        hotspotShowWebQr = false;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_REMOTE_MODE, activeRemoteMode)
                .apply();
        renderRemoteSheetContent(true);
    }

    private void handleRemoteModePrimaryAction() {
        if (activeRemoteMode == 1 && carHotspotHelper != null) {
            if (carHotspotHelper.isHotspotActive()) {
                carHotspotHelper.stopHotspot();
                hotspotShowWebQr = false;
                renderRemoteSheetContent(true);
            } else {
                carHotspotHelper.startHotspot((active, ssid, pass, msg) -> mainHandler.post(() -> {
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                    renderRemoteSheetContent(true);
                    if (active) {
                        mainHandler.postDelayed(() -> {
                            if (!isFinishing()) renderRemoteSheetContent(true);
                        }, 900L);
                    }
                }));
            }
        }
    }

    /**
     * App vừa mở, YouTube còn đang khởi động: nhớ việc vừa bấm để tự làm khi xong thay vì bắt người lái bấm lại.
     *
     * @return false nếu YouTube đã sẵn sàng, cứ làm ngay.
     */
    private boolean waitForYouTube(Runnable action) {
        if (ytResolver != null) return false;
        youTubeReadyAction = action;
        txtVideoStatus.setText("Đang khởi động YouTube, xong sẽ tự chạy...");
        progressVideo.setVisibility(View.VISIBLE);
        dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
        if (startupFinished) { // lúc mở app đã thử đủ số lần mà không được: thử lại vì đang cần dùng
            startupFinished = false;
            startupAttempts = 0;
            startBackgroundStartup(getApplicationContext());
        }
        return true;
    }

    private void handleSearchOrPlay() {
        hideYtSuggestPanel();
        String query = edtVideoId.getText().toString().trim();
        if (query.isEmpty()) {
            Toast.makeText(this, "Nhập tên bài hát hoặc link YouTube", Toast.LENGTH_SHORT).show();
            return;
        }
        hideKeyboard();
        if (isShowingAppGrid) showAppGridPage(false);
        if (isRouteExpanded && !dualAppMode) setRouteExpanded(false);

        if (YouTubeResolver.isDirectMediaUrl(query)
                || (YouTubeResolver.extractVideoId(query) != null && !YouTubeResolver.looksLikeAWord(query))) {
            layoutSearchResults.setVisibility(View.GONE);
            preferRelatedRadioNext = true;
            resolveAndPlay(query, null, "YouTube Direct", -1);
            return;
        }

        if (query.equals(runningQuery)) { // bấm dồn lúc mạng chậm: tìm lại từ đầu thì chỉ lâu thêm
            searchReconnect.runNow();
            return;
        }
        cancelSearch();
        final int seq = searchSeq;
        recordSearchQuery(query);
        if (waitForYouTube(() -> runSearch(query, seq))) return;
        setLoadingState("Đang tìm: " + query + "...");
        runSearch(query, seq);
    }

    /** Chỉ tìm và hiện danh sách; bài đang phát, đang tải hay đang chờ mạng vẫn tiếp tục như thường. */
    private void runSearch(final String query, final int seq) {
        runningQuery = query;
        ytResolver.search(query, false, new YouTubeResolver.SearchCallback() {
            @Override
            public void onSuccess(List<YouTubeResolver.SearchItem> items) {
                if (seq != searchSeq) return;
                runningQuery = "";
                searchReconnect.reset();
                if (!ytReconnect.isWaiting()) playbackNotice = "";
                progressVideo.setVisibility(View.GONE);
                currentResults.clear();
                currentResults.addAll(items);
                updateShowResultsButtonState();

                if (items.isEmpty()) {
                    setErrorState("Không tìm thấy video nào");
                } else {
                    dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
                    txtVideoStatus.setText("Tìm thấy " + items.size() + " bài - Chọn để phát");
                    showYouTubeHistoryPanel(HISTORY_TAB_RESULTS);
                }
            }

            @Override
            public void onError(String message) {
                if (seq != searchSeq) return;
                onSearchFailed(message, searchReconnect, () -> runSearch(query, seq));
                if (!searchReconnect.isWaiting()) runningQuery = "";
            }
        });
    }

    /** Bỏ việc tìm danh sách đang chạy hoặc đang chờ mạng. */
    private void cancelSearch() {
        searchSeq++;
        runningQuery = "";
        searchReconnect.reset();
    }

    /** Tìm bài bị lỗi: do mạng thì tự tìm lại, ngược lại báo lỗi. */
    private void onSearchFailed(String message, ReconnectScheduler reconnect, final Runnable searchAgain) {
        hideAllYouTubeVideoSurfaces();
        if (!AudioErrorText.isWorthWaiting(message)) {
            setErrorState(message);
            return;
        }
        int attempt = retryLater(reconnect, message, () -> {
            if (isFinishing()) return;
            txtVideoStatus.setText("Đang tìm lại...");
            searchAgain.run();
        });
        if (attempt == 0) {
            setErrorState(friendlyConnectionError(message));
            return;
        }
        showReconnectStatus(message, attempt, "tìm lại");
        // Trả lại danh sách bài đang xem thay vì để màn hình trống trong lúc chờ mạng.
        if (!hasActiveTrackLoaded() && !isShowingAppGrid
                && (layoutSearchResults == null || layoutSearchResults.getVisibility() != View.VISIBLE)) {
            if (layoutAudioStage != null) layoutAudioStage.setVisibility(View.GONE);
            layoutIdleWelcome.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Hẹn làm lại một việc với YouTube. Máy chưa vào mạng nào thì chỉ ngồi chờ, không tính là một lần thử.
     *
     * @return lần thử thứ mấy, hoặc 0 nếu đã thử đủ và không hẹn nữa
     */
    private int retryLater(ReconnectScheduler reconnect, String reason, Runnable action) {
        if (NetHealthChecker.isTransportConnected(this)) {
            return reconnect.schedule(action, AudioErrorText.troubleOf(reason));
        }
        return reconnect.waitForNetwork(action) ? reconnect.attempts() + 1 : 0;
    }

    private static String friendlyConnectionError(String reason) {
        return AudioErrorText.friendlyMessage(reason, TlsHelper.isSystemClockSuspicious(), System.currentTimeMillis());
    }

    /**
     * Chỉ đổi dòng trạng thái, không đổi bố cục, vì người dùng có thể đang xem danh sách khác trong lúc chờ. Đang chờ
     * thì không để vòng xoay chạy: nó bắt đầu xe vẽ lại màn hình liên tục, bấm gì cũng chậm.
     */
    private void showReconnectStatus(String reason, int attempt, String todo) {
        boolean wrongClock = AudioErrorText.isTlsProblem(reason) && TlsHelper.isSystemClockSuspicious();
        playbackNotice = wrongClock
                ? friendlyConnectionError(reason)
                : AudioErrorText.reconnectMessage(reason, !NetHealthChecker.isTransportConnected(this), attempt, todo);
        txtVideoStatus.setText(playbackNotice);
        progressVideo.setVisibility(View.GONE);
        dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
        updateAudioStageUi();
    }

    /** Bắt đầu một yêu cầu phát mới: bỏ mọi việc đang chờ nối lại của yêu cầu cũ. */
    private int beginNewRequest() {
        ytReconnect.reset();
        pendingTrack = null;
        youTubeReadyAction = null;
        trackPlayRequestedMs = 0L; // đồng hồ canh luồng đứng chỉ chạy lại khi bài mới được nạp vào trình phát
        return ++requestSeq;
    }

    private void quickPlayKeyword(String keyword) {
        hideKeyboard();
        hideYtSuggestPanel();
        if (isShowingAppGrid) showAppGridPage(false);
        if (isRouteExpanded && !dualAppMode) setRouteExpanded(false);
        setSearchInputSilently(keyword);
        ytSearchDraft = keyword;
        recordSearchQuery(keyword);
        cancelSearch();
        final int seq = beginNewRequest();
        if (waitForYouTube(() -> runSearchAndPlay(keyword, seq))) return;
        runSearchAndPlay(keyword, seq);
        setLoadingState("Đang tìm & phát: " + keyword + "...");
        updateNowPlayingUi();
    }

    private void runSearchAndPlay(final String keyword, final int seq) {
        startAsking(seq, false);
        ytResolver.search(keyword, false, new YouTubeResolver.SearchCallback() {
            @Override
            public void onSuccess(List<YouTubeResolver.SearchItem> items) {
                if (!gotAnswer(seq)) return;
                ytReconnect.reset();
                currentResults.clear();
                currentResults.addAll(items);
                updateShowResultsButtonState();
                if (items.isEmpty()) {
                    setErrorState("Không tìm thấy bài hát phù hợp");
                    return;
                }
                preferRelatedRadioNext = false;
                activeSearchPanelTab = HISTORY_TAB_RESULTS;
                refreshSearchPanelList();
                layoutSearchResults.setVisibility(View.GONE);
                consecutiveFailedTracks = 0;
                tryPlayListFromIndex(items, 0, seq);
            }

            @Override
            public void onError(String message) {
                if (!gotAnswer(seq)) return;
                onSearchFailed(message, ytReconnect, () -> runSearchAndPlay(keyword, seq));
            }
        });
    }

    private void tryPlayListFromIndex(final List<YouTubeResolver.SearchItem> items, final int index, final int seq) {
        int cap = items != null ? Math.min(6, items.size()) : 0;
        tryPlayListFromIndex(items, index, seq, cap);
    }

    private void tryPlayListFromIndex(final List<YouTubeResolver.SearchItem> items, final int index, final int expectedSeq, final int attemptsRemaining) {
        if (expectedSeq != requestSeq) return;
        if (items == null || items.isEmpty() || index < 0 || index >= items.size() || attemptsRemaining <= 0) {
            setErrorState("Không lấy được luồng phát, bấm DS để chọn bài khác");
            return;
        }
        // Số riêng cho mỗi bài: mạng chậm thì link của bài trước có thể về sau khi đã bấm chuyển bài.
        final int seq = beginNewRequest();
        if (waitForYouTube(() -> tryPlayListFromIndex(items, index, seq, attemptsRemaining))) return;
        webAudioFallbackAttempted = false;
        streamSwitches = 0;
        playerRebuiltForTrack = false;
        plannedNextVideoId = "";
        playingLocalPlaylist = false;
        preferredAudioOnly = true;
        compatAudioOnlyActive = true;
        currentLocalIndex = -1;
        currentPlayIndex = index;
        final YouTubeResolver.SearchItem item = items.get(index);
        if (item.videoId != null && !item.videoId.isEmpty()) {
            activeWebVideoId = item.videoId;
        }
        hideAllYouTubeVideoSurfaces();
        setLoadingState("Đang tải nhạc: " + item.title);
        currentTrackTitle = item.title;
        currentTrackSub = item.author != null && !item.author.isEmpty() ? item.author : "YouTube";
        fetchAndPlay(seq, item.videoId, item.title, item.author, 0L);
        updateAudioStageUi();
        updateNowPlayingUi();
        warmUpPlayer();
    }

    /** Xin luồng nhạc của một bài rồi phát từ vị trí cho trước; không xin được thì tự nối lại hoặc chuyển bài. */
    private void fetchAndPlay(
            final int seq, String inputOrVideoId, final String title, final String author, final long positionMs) {
        startAsking(seq, true);
        ytResolver.resolve(inputOrVideoId, new YouTubeResolver.ResolveCallback() {
            @Override
            public void onSuccess(YouTubeResolver.StreamResult result) {
                if (gotAnswer(seq)) playResolvedStream(result, title, author, positionMs);
            }

            @Override
            public void onError(String message) {
                if (!gotAnswer(seq)) return;
                lastAudioErrorDetail = message;
                onTrackAudioUnavailable(seq, message);
            }
        });
    }

    private void resolveAndPlay(final String inputOrVideoId, final String overrideTitle, final String overrideAuthor, final int listIndex) {
        if (ytResolver == null && !LocalMediaRepository.isLocalMediaUri(inputOrVideoId)) {
            beginNewRequest();
            waitForYouTube(() -> resolveAndPlay(inputOrVideoId, overrideTitle, overrideAuthor, listIndex));
            return;
        }
        final String directVid = YouTubeResolver.extractVideoId(inputOrVideoId);
        if (directVid != null && isAskingYouTube() && streamAskedAtMs > 0L
                && directVid.equals(YouTubeResolver.extractVideoId(activeWebVideoId))) {
            return; // máy chậm nên chạm dồn vào cùng một bài: lần chạm đầu đang tải rồi
        }
        cancelSearch();
        consecutiveFailedTracks = 0;
        cancelScheduledNextTrackPrewarm();
        webAudioFallbackAttempted = false;
        streamSwitches = 0;
        playerRebuiltForTrack = false;
        plannedNextVideoId = "";
        playingLocalPlaylist = false;
        currentLocalIndex = -1;
        currentPlayIndex = listIndex;
        final int seq = beginNewRequest();
        if (LocalMediaRepository.isLocalMediaUri(inputOrVideoId)) {
            boolean vidGuess = inputOrVideoId.toLowerCase(Locale.ROOT).endsWith(".mp4")
                    || inputOrVideoId.toLowerCase(Locale.ROOT).endsWith(".mkv")
                    || inputOrVideoId.toLowerCase(Locale.ROOT).endsWith(".avi");
            playLocalMediaItem(0, Collections.singletonList(new LocalMediaRepository.LocalMediaItem(
                    inputOrVideoId,
                    overrideTitle != null && !overrideTitle.isEmpty() ? overrideTitle : "Tệp trên xe",
                    overrideAuthor != null ? overrideAuthor : "Trên xe",
                    "",
                    vidGuess,
                    0L)));
            return;
        }
        preferredAudioOnly = true;
        compatAudioOnlyActive = true;
        preferWebYouTube = false;
        // Từ khóa hoặc link nơi khác thì chưa biết mã video: xóa mã cũ để lúc nối lại không phát nhầm bài trước.
        activeWebVideoId = directVid != null ? directVid : "";
        hideAllYouTubeVideoSurfaces();

        setLoadingState("Đang tải nhạc Audio...");
        if (overrideTitle != null && !overrideTitle.isEmpty()) {
            currentTrackTitle = overrideTitle;
            currentTrackSub = overrideAuthor != null && !overrideAuthor.isEmpty() ? overrideAuthor : "YouTube";
        } else {
            currentTrackTitle = "Đang tải nhạc YouTube...";
            currentTrackSub = overrideAuthor != null && !overrideAuthor.isEmpty() ? overrideAuthor : "YouTube Audio";
        }
        fetchAndPlay(seq, inputOrVideoId, overrideTitle, overrideAuthor, 0L);
        updateAudioStageUi();
        updateNowPlayingUi();
        warmUpPlayer();
    }

    private void playYouTubeAudioInWebView(final String videoId, String overrideTitle, String overrideAuthor, final int seq) {
        // Tuyệt đối không mở WebView trên đầu xe: báo lỗi gọn hoặc chuyển bài
        if (seq != requestSeq) return;
        webAudioFallbackAttempted = true;
        shutdownYouTubeWebView();
        releaseLegacyWebView();
        hideAllYouTubeVideoSurfaces();
        onTrackAudioUnavailable(seq, lastAudioErrorDetail);
    }

    /** Gỡ hẳn WebView trên máy Android < 5.0 để không bao giờ vẽ đè lên giao diện và đỡ tốn RAM. */
    private void releaseLegacyWebView() {
        if (youtubeWebView == null) return;
        try {
            youtubeWebView.stopLoading();
            youtubeWebView.setVisibility(View.GONE);
            android.view.ViewParent parent = youtubeWebView.getParent();
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(youtubeWebView);
            }
            youtubeWebView.removeAllViews();
            youtubeWebView.destroy();
        } catch (Throwable ignored) {
        }
        youtubeWebView = null;
    }

    /** Tắt hẳn nguồn phát WebView (nếu có) và ẩn nó đi. */
    private void shutdownYouTubeWebView() {
        boolean wasWebActive = webEngineActive || webEmbedLoaded || webAudioOnlyMode;
        webEngineActive = false;
        webFallbackMobileMode = false;
        webAudioOnlyMode = false;
        webIsPlaying = false;
        webEmbedLoaded = false;
        if (youtubeWebView != null && (wasWebActive || youtubeWebView.getVisibility() == View.VISIBLE)) {
            try {
                youtubeWebView.stopLoading();
                youtubeWebView.setVisibility(View.GONE);
                youtubeWebView.setAlpha(0f);
                youtubeWebView.loadUrl("about:blank");
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Rớt mạng khi đang lấy link hoặc đang phát: giữ nguyên bài và vị trí, tự nối lại cho tới khi có mạng.
     *
     * @return false nếu không nối lại được (đã thử đủ số lần, không phải bài YouTube) để báo lỗi như thường.
     */
    private boolean keepTryingCurrentTrack(final int seq, final String reason) {
        String vid = YouTubeResolver.extractVideoId(activeWebVideoId);
        if (vid == null || ytResolver == null || playingLocalPlaylist) return false;
        // Đã tự tìm máy chủ thật mà vẫn bị chặn: thử mãi chỉ làm máy ì thêm, nên báo cho người lái biết.
        boolean giveUp = (ytReconnect.inARow(ReconnectScheduler.Trouble.CERTIFICATE) >= 2
                && AudioErrorText.isCertificateProblem(reason) && !TlsHelper.isSystemClockSuspicious())
                || (ytReconnect.inARow(ReconnectScheduler.Trouble.REFUSED) >= MAX_REFUSED_RETRIES
                && AudioErrorText.isYouTubeRefusing(reason));
        rememberCurrentTrack(vid);
        trackPlayRequestedMs = 0L;
        trackConfirmedAdvancing = false;
        hideAllYouTubeVideoSurfaces();
        if (player != null) {
            try {
                player.stop();
            } catch (Throwable ignored) {
            }
        }
        if (giveUp) return false;
        // Cứ vài lần không nối được tới máy chủ của link này thì xin link mới, thường được máy chủ khác.
        if (ytReconnect.attempts() % 3 == 2) ytResolver.invalidateCachedStream(vid);
        int attempt = retryLater(ytReconnect, reason, () -> {
            if (seq != requestSeq || isFinishing()) return;
            if (NetHealthChecker.isTransportConnected(this)) playPendingTrack(seq);
            else keepTryingCurrentTrack(seq, reason);
        });
        if (attempt == 0) return false;
        showReconnectStatus(reason, attempt, "nối lại");
        updateNowPlayingUi();
        updateMediaSessionState();
        return true;
    }

    /** Nhớ bài đang nghe và vị trí của nó. Đang nối lại dở thì giữ nguyên vị trí đã nhớ từ trước. */
    private void rememberCurrentTrack(String vid) {
        if (pendingTrack != null && vid.equals(pendingTrack.videoId)) return;
        long positionMs = player != null && vid.equals(playerVideoId) && !isPlayingLive()
                ? Math.max(0L, player.getCurrentPosition()) : 0L;
        pendingTrack = new PendingTrack(vid, currentTrackTitle, currentTrackSub, positionMs);
    }

    private void playPendingTrack(final int seq) {
        final PendingTrack track = pendingTrack;
        if (track == null || ytResolver == null) return;
        trackPlayRequestedMs = 0L;
        playbackNotice = "";
        txtVideoStatus.setText("Đang nối lại: " + track.title);
        progressVideo.setVisibility(View.VISIBLE);
        final String title = track.title != null && track.title.startsWith("Đang tải") ? null : track.title;
        fetchAndPlay(seq, track.videoId, title, track.author, track.positionMs);
    }

    /** Bấm nút phát khi bài đang chờ mạng hoặc đã báo lỗi mạng: nối lại ngay, và luôn cho thấy là đã nhận lệnh. */
    private boolean resumePendingTrackNow() {
        final PendingTrack track = pendingTrack;
        if (track == null || playingLocalPlaylist || isAnyPlaying()) return false;
        if (ytReconnect.runNow()) return true;
        if (isMusicWanted()) {
            txtVideoStatus.setText("Vẫn đang nối, chờ chút: " + track.title);
            return true;
        }
        activeWebVideoId = track.videoId;
        currentTrackTitle = track.title;
        currentTrackSub = track.author;
        int seq = beginNewRequest();
        pendingTrack = track;
        playPendingTrack(seq);
        updateNowPlayingUi();
        return true;
    }

    /**
     * Bài hiện tại không lấy được âm thanh. Không mở video/trang web: lỗi mạng hoặc YouTube tạm từ chối thì tự nối lại,
     * lỗi riêng của bài thì tự chuyển bài (tối đa MAX_AUTO_SKIP_FAILED_TRACKS bài liên tiếp).
     */
    private void onTrackAudioUnavailable(final int seq, String reason) {
        if (seq != requestSeq) return;
        NetTrace.add("Không phát được \"" + currentTrackTitle + "\": " + reason);
        FailureLog.addAsync(getFilesDir(), "\"" + currentTrackTitle + "\": " + reason);
        if (AudioErrorText.isWorthWaiting(reason) && keepTryingCurrentTrack(seq, reason)) return;
        final boolean hadSound = trackConfirmedAdvancing;
        trackPlayRequestedMs = 0L;
        trackConfirmedAdvancing = false;
        consecutiveFailedTracks++;
        hideAllYouTubeVideoSurfaces();
        if (player != null) {
            try {
                player.stop();
            } catch (Throwable ignored) {
            }
        }
        if (progressVideo != null) {
            progressVideo.setVisibility(View.GONE);
        }
        boolean hasOtherTracks = (currentPlayIndex >= 0 && currentResults.size() > 1)
                || (preferRelatedRadioNext && hadSound
                && activeWebVideoId != null && !activeWebVideoId.isEmpty());
        if (consecutiveFailedTracks < MAX_AUTO_SKIP_FAILED_TRACKS
                && hasOtherTracks
                && !AudioErrorText.isWorthWaiting(reason)) {
            setLoadingState("Bài này chưa phát được, đang chuyển bài khác...");
            mainHandler.postDelayed(() -> {
                if (seq == requestSeq && !isFinishing()) {
                    playNextTrackOrRandomRelated(false, seq);
                }
            }, 600L);
            return;
        }
        consecutiveFailedTracks = 0;
        if (currentStreamResult == null && !isAnyPlaying()) {
            activeWebVideoId = "";
            if (currentTrackTitle != null && currentTrackTitle.startsWith("Đang tải")) {
                currentTrackTitle = "Chưa phát bài hát nào";
            }
        }
        setErrorState(friendlyConnectionError(reason));
        updateAudioStageUi();
        updateMediaSessionState();
    }

    private static String describePlaybackError(PlaybackException error) {
        if (error == null) return "";
        StringBuilder sb = new StringBuilder(error.getErrorCodeName());
        Throwable t = error.getCause();
        int depth = 0;
        while (t != null && depth++ < 6) {
            sb.append(" | ").append(t.getClass().getName());
            if (t.getMessage() != null) {
                sb.append(": ").append(t.getMessage());
            }
            if (t instanceof HttpDataSource.HttpDataSourceException) {
                sb.append(" @").append(((HttpDataSource.HttpDataSourceException) t).dataSpec.uri.getHost());
            }
            t = t.getCause();
        }
        return sb.toString();
    }

    private void playYouTubeInWebView(final String videoId, String overrideTitle, String overrideAuthor, final int seq) {
        // Strictly Audio-Only: never open full video WebView on car head unit
        playYouTubeAudioInWebView(videoId, overrideTitle, overrideAuthor, seq);
        if (true) return;
        final String safeVid = videoId.replaceAll("[^a-zA-Z0-9_-]", "");
        activeWebVideoId = safeVid;
        currentTrackTitle = (overrideTitle != null && !overrideTitle.isEmpty()) ? overrideTitle : ("YouTube • " + safeVid);
        currentTrackSub = (overrideAuthor != null && !overrideAuthor.isEmpty()) ? overrideAuthor : "YouTube Gốc";

        webEngineActive = true;
        webFallbackMobileMode = false;
        webAudioOnlyMode = false;
        webIsPlaying = false;
        webPositionMs = 0L;
        webDurationMs = 0L;

        if (player != null) {
            player.pause();
            player.stop();
        }
        if (playerView != null) {
            playerView.hideController();
            playerView.setVisibility(View.GONE);
        }
        if (playerViewTexture != null) {
            playerViewTexture.hideController();
            playerViewTexture.setVisibility(View.GONE);
        }
        if (layoutAudioStage != null) {
            layoutAudioStage.setVisibility(View.GONE);
        }
        layoutIdleWelcome.setVisibility(View.GONE);
        youtubeWebView.setClickable(true);
        youtubeWebView.setFocusable(true);
        youtubeWebView.setVisibility(View.VISIBLE);
        recordTrackPlayed(safeVid, currentTrackTitle, currentTrackSub);
        claimSteeringWheelMediaFocus();
        setLoadingState(currentTrackTitle);
        updateNowPlayingUi();
        updateMediaSessionState();

        if (webEmbedLoaded) {
            youtubeWebView.loadUrl("javascript:ytLoad('" + safeVid + "')");
            return;
        }
        CarThreads.start("web-embed", CarThreads.WAITED_FOR, () -> {
            final int port = remoteServer != null ? remoteServer.waitUntilReadyPort(1500L) : 8080;
            mainHandler.post(() -> {
                if (isFinishing() || seq != requestSeq || !webEngineActive) return;
                youtubeWebView.loadUrl("http://localhost:" + port + "/yt-embed?v=" + safeVid);
            });
        });
    }

    private void playLocalMediaItem(int index, List<LocalMediaRepository.LocalMediaItem> items) {
        if (items == null || items.isEmpty()) return;
        int safeIdx = Math.max(0, Math.min(items.size() - 1, index));
        LocalMediaRepository.LocalMediaItem item = items.get(safeIdx);
        beginNewRequest();
        playerVideoId = "";
        returnToAudioStageOnChannelBack = false;
        playingLocalPlaylist = true;
        currentLocalIndex = safeIdx;
        activeWebVideoId = "";
        webAudioFallbackAttempted = true;

        boolean audioMode = !item.isVideo;
        compatAudioOnlyActive = audioMode;
        preferredAudioOnly = audioMode;
        preferWebYouTube = false;

        cancelScheduledNextTrackPrewarm();
        hideAllYouTubeVideoSurfaces();
        activeCompatTier = audioMode ? COMPAT_TIER_DEFAULT : preferredCompatTier;
        currentStreamResult = new YouTubeResolver.StreamResult(
                item.title,
                item.uriString,
                audioMode ? item.uriString : null,
                false,
                Collections.emptyList(),
                null);
        currentActiveVideoUrl = item.uriString;
        currentActiveQualityLabel = audioMode ? "Audio" : "Video";
        currentTrackTitle = item.title;
        currentTrackSub = item.subtitle != null && !item.subtitle.isEmpty() ? item.subtitle : (audioMode ? "Nhạc trên xe" : "Video trên xe");

        if (layoutIdleWelcome != null) {
            layoutIdleWelcome.setVisibility(View.GONE);
        }
        int buildTier = audioMode ? COMPAT_TIER_DEFAULT : preferredCompatTier;
        if (!audioMode) inflateVideoViews();
        ensurePlayerMatchesTier(buildTier, !audioMode);
        if (audioMode) {
            if (playerView != null) {
                playerView.hideController();
                playerView.setVisibility(View.GONE);
            }
            if (playerViewTexture != null) {
                playerViewTexture.hideController();
                playerViewTexture.setVisibility(View.GONE);
            }
            updateAudioStageUi();
        } else {
            if (layoutAudioStage != null) {
                layoutAudioStage.setVisibility(View.GONE);
            }
            PlayerView activePv = getActivePlayerView();
            if (activePv != null) {
                activePv.setVisibility(View.VISIBLE);
                activePv.setControllerAutoShow(true);
            }
        }
        txtVideoStatus.setText((audioMode ? "[Nhạc xe] " : "[Video xe] ") + currentTrackTitle);
        dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
        progressVideo.setVisibility(View.VISIBLE);

        MediaSource source = buildMediaSource(item.uriString, null, false);
        trackConfirmedAdvancing = false;
        playbackGuard.restart();
        applyExoQualityAndSpeed();
        applyCurrentMixedVolumeToPlayer();
        player.setMediaSource(source);
        player.prepare();
        player.play();
        claimSteeringWheelMediaFocus();
        updateAdjustmentButtonsUi();
        updateAudioStageUi();
        updateNowPlayingUi();
        updateMediaSessionState();
    }

    private void playResolvedStream(
            YouTubeResolver.StreamResult result, String overrideTitle, String overrideAuthor, long positionMs) {
        currentStreamResult = result;
        if (!result.videoId.isEmpty()) activeWebVideoId = result.videoId;
        returnToAudioStageOnChannelBack = false;
        preferredAudioOnly = true;
        if (ytResolver == null) {
            Toast.makeText(this, "Đang khởi tạo trình phát, vui lòng thử lại...", Toast.LENGTH_SHORT).show();
            return;
        }
        preferWebYouTube = false;
        boolean audioMode = true;
        compatAudioOnlyActive = true;
        cancelScheduledNextTrackPrewarm();
        hideAllYouTubeVideoSurfaces();
        activeCompatTier = COMPAT_TIER_AUDIO_OR_WEB;
        YouTubeResolver.QualityOption chosen = result.findBestForMaxHeight(getEffectiveMaxResolveHeight());
        String chosenVideoUrl = chosen != null ? chosen.videoUrl : result.videoUrl;
        currentActiveVideoUrl = chosenVideoUrl != null ? chosenVideoUrl : "";
        currentActiveQualityLabel = audioMode
                ? "Audio"
                : (chosen != null ? chosen.label : (result.isHls ? "Auto" : "MP4"));

        String displayTitle = (overrideTitle != null && !overrideTitle.isEmpty())
                ? overrideTitle
                : result.title;
        currentTrackTitle = displayTitle != null && !displayTitle.isEmpty() ? displayTitle : "YouTube Video";
        currentTrackSub = (overrideAuthor != null && !overrideAuthor.isEmpty()) ? overrideAuthor : "YouTube CarPlay";

        layoutIdleWelcome.setVisibility(View.GONE);
        int buildTier = audioMode ? COMPAT_TIER_DEFAULT : activeCompatTier;
        ensurePlayerMatchesTier(buildTier, !audioMode);
        if (audioMode) {
            if (player != null) {
                player.clearVideoSurface();
            }
            if (playerView != null) {
                playerView.hideController();
                playerView.setVisibility(View.GONE);
            }
            if (playerViewTexture != null) {
                playerViewTexture.hideController();
                playerViewTexture.setVisibility(View.GONE);
            }
            updateAudioStageUi();
        } else {
            if (layoutAudioStage != null) {
                layoutAudioStage.setVisibility(View.GONE);
            }
            PlayerView activePv = getActivePlayerView();
            if (activePv != null) {
                activePv.setVisibility(View.VISIBLE);
                activePv.setControllerAutoShow(true);
            }
        }
        txtVideoStatus.setText(audioMode ? ("[Audio] " + currentTrackTitle) : currentTrackTitle);
        dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
        progressVideo.setVisibility(View.VISIBLE);

        MediaSource source;
        if (result.segments != null) {
            source = new ProgressiveMediaSource.Factory(() -> new SabrDataSource(result.segments))
                    .setLoadErrorHandlingPolicy(new CarLoadErrorPolicy())
                    .createMediaSource(MediaItem.fromUri(SabrDataSource.ANY_URI));
        } else if (audioMode) {
            boolean hasSepAudio = result.audioUrl != null && !result.audioUrl.isEmpty();
            String audioPlayUrl = hasSepAudio ? result.audioUrl : chosenVideoUrl;
            source = buildMediaSource(audioPlayUrl, null, !hasSepAudio && result.isHls);
        } else {
            source = buildMediaSource(chosenVideoUrl, result.audioUrl, result.isHls);
        }
        trackConfirmedAdvancing = false;
        playbackGuard.restart();
        applyExoQualityAndSpeed();
        applyCurrentMixedVolumeToPlayer();
        if (positionMs > 2000L && !result.isLive) player.setMediaSource(source, positionMs);
        else player.setMediaSource(source);
        player.prepare();
        player.play();
        String loadedVid = YouTubeResolver.extractVideoId(activeWebVideoId);
        playerVideoId = loadedVid != null ? loadedVid : "";
        recordTrackPlayed(activeWebVideoId, currentTrackTitle, currentTrackSub);
        claimSteeringWheelMediaFocus();
        updateAdjustmentButtonsUi();
        updateAudioStageUi();
        updateNowPlayingUi();
        updateMediaSessionState();
    }

    private MediaSource buildMediaSource(String videoUrl, String audioUrl, boolean isHls) {
        DataSource.Factory dsFactory = playbackDataSourceFactory != null ? playbackDataSourceFactory : httpDataSourceFactory;
        if (audioUrl != null && !audioUrl.isEmpty()) {
            return new MergingMediaSource(
                    progressiveSource(dsFactory, videoUrl), progressiveSource(dsFactory, audioUrl));
        }
        if (isHls) {
            return new HlsMediaSource.Factory(dsFactory)
                    .setLoadErrorHandlingPolicy(new CarLoadErrorPolicy())
                    .createMediaSource(MediaItem.fromUri(videoUrl));
        }
        return progressiveSource(dsFactory, videoUrl);
    }

    private static MediaSource progressiveSource(DataSource.Factory dsFactory, String url) {
        ProgressiveMediaSource.Factory factory = new ProgressiveMediaSource.Factory(dsFactory);
        if (url != null && url.startsWith("http")) {
            factory.setLoadErrorHandlingPolicy(new CarLoadErrorPolicy());
        }
        return factory.createMediaSource(MediaItem.fromUri(url));
    }

    private void updateAudioStageUi() {
        if (layoutAudioStage == null) return;
        boolean hiddenByOverlay = (isRouteExpanded && !dualAppMode)
                || isShowingAppGrid
                || (layoutIdleWelcome != null && layoutIdleWelcome.getVisibility() == View.VISIBLE)
                || (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE);
        boolean showStage = (!webEngineActive || webAudioOnlyMode)
                && (compatAudioOnlyActive || preferredAudioOnly)
                && !hiddenByOverlay;
        layoutAudioStage.setVisibility(showStage ? View.VISIBLE : View.GONE);
        boolean playing = isAnyPlaying();
        if (vinylAudioStage != null) {
            vinylAudioStage.setPlaying(showStage && playing);
        }
        if (vinylRightSolo != null) {
            boolean showRightSolo = layoutRightSoloArt != null && layoutRightSoloArt.getVisibility() == View.VISIBLE;
            vinylRightSolo.setPlaying(showRightSolo && playing);
        }
        if (btnStagePlayPause != null) {
            btnStagePlayPause.setImageDrawable(playing || isAskingYouTube() ? iconDashPauseWhite : iconDashPlayWhite);
        }
        refreshActiveArtwork();
        updateYouTubeTopBarReturnHomeUi();
        if (!showStage) return;
        if (playerView != null) {
            playerView.hideController();
            playerView.setVisibility(View.GONE);
        }
        if (playerViewTexture != null) {
            playerViewTexture.hideController();
            playerViewTexture.setVisibility(View.GONE);
        }
        setTextIfChanged(txtAudioStageTitle, currentTrackTitle);
        if (txtAudioStageSub != null) {
            String artist = (currentTrackSub != null && !currentTrackSub.isEmpty()) ? currentTrackSub : "Nhạc";
            String state = ytDownloadInProgress
                    ? (ytDownloadPercent >= 0 ? ("Đang lưu USB " + ytDownloadPercent + "%") : "Đang lưu USB...")
                    : playing ? "Đang quay đĩa Vinyl"
                    : isMusicWanted() ? "Đang tải nhạc..." : "Tạm dừng • Tiết kiệm 4G";
            boolean hasNotice = !playbackNotice.isEmpty() && !playing;
            if (styleChanged(txtAudioStageSub, hasNotice)) txtAudioStageSub.setMaxLines(hasNotice ? 2 : 1);
            setTextIfChanged(txtAudioStageSub, hasNotice ? playbackNotice : artist + " • " + state);
        }
        if (btnAudioRandomToggle != null) {
            CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
            btnAudioRandomToggle.setImageDrawable(randomNextEnabled ? iconShuffleOn : iconShuffleOff);
            if (styleChanged(btnAudioRandomToggle, cockpitThemeId + "|" + randomNextEnabled)) {
                btnAudioRandomToggle.setBackgroundDrawable(randomNextEnabled
                        ? CockpitThemeEngine.makeRoundedRect(this, s.accentSoft, s.subCardStroke, 14)
                        : CockpitThemeEngine.makeInteractiveRect(
                                this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
            }
        }
        if (btnAudioFavorite != null) {
            boolean isFav = ytLibrary != null && ytLibrary.isFavorite(activeWebVideoId);
            btnAudioFavorite.setImageDrawable(isFav ? iconFavOn : iconFavOff);
        }
    }

    private Bitmap shownMapMusicCover;

    /** @param cover ảnh bìa vuông, hoặc null để hiện hình nốt nhạc mặc định */
    private void showMapMusicCover(Bitmap cover) {
        if (imgMapMusicCover == null) return;
        if (cover == null) {
            imgMapMusicCover.setImageDrawable(iconMapDefaultCover);
        } else if (cover != shownMapMusicCover) {
            imgMapMusicCover.setImageBitmap(cover);
        }
        shownMapMusicCover = cover;
    }

    private void refreshActiveArtwork() {
        String safeVid = (!playingLocalPlaylist && activeWebVideoId != null)
                ? YouTubeResolver.extractVideoId(activeWebVideoId) : null;
        if (safeVid == null || safeVid.isEmpty()) {
            lastArtworkLoadedVideoId = "";
            if (vinylAudioStage != null) vinylAudioStage.setArtworkBitmap(null);
            if (vinylRightSolo != null) vinylRightSolo.setArtworkBitmap(null);
            showMapMusicCover(null);
            return;
        }
        Bitmap cachedRaw = ytThumbCache.get("raw_" + safeVid);
        Bitmap cachedSq = ytThumbCache.get("sq_" + safeVid);
        if (cachedRaw != null && !cachedRaw.isRecycled()) {
            if (vinylAudioStage != null) vinylAudioStage.setArtworkBitmap(cachedRaw);
            if (vinylRightSolo != null) vinylRightSolo.setArtworkBitmap(cachedRaw);
            showMapMusicCover(cachedSq != null && !cachedSq.isRecycled() ? cachedSq : cachedRaw);
            lastArtworkLoadedVideoId = safeVid;
            return;
        }
        if (safeVid.equals(lastArtworkLoadedVideoId)) return;
        lastArtworkLoadedVideoId = safeVid;
        showMapMusicCover(null);
        fetchYouTubeThumbAsync(safeVid, null, vinylAudioStage);
    }

    /**
     * Nạp ảnh bìa: bộ nhớ RAM, rồi ảnh đã lưu trên máy, cuối cùng mới tải từ YouTube. Danh sách chỉ dùng ảnh
     * vuông nhỏ nên ảnh gốc chỉ giữ trong RAM cho bài đang phát.
     */
    private void fetchYouTubeThumbAsync(
            final String videoId,
            final ImageView targetImg,
            final VinylRecordView targetVinyl) {
        if (videoId == null || videoId.isEmpty()) return;
        Bitmap cachedRaw = ytThumbCache.get("raw_" + videoId);
        Bitmap cachedSq = ytThumbCache.get("sq_" + videoId);
        if (targetVinyl != null && cachedRaw != null) targetVinyl.setArtworkBitmap(cachedRaw);
        if (targetImg != null && cachedSq != null && videoId.equals(targetImg.getTag())) {
            targetImg.setImageBitmap(cachedSq);
        }
        boolean needSquare = targetImg != null && cachedSq == null;
        boolean needRaw = targetVinyl != null && cachedRaw == null;
        if (!needSquare && !needRaw) return;
        if (needSquare) {
            List<java.lang.ref.WeakReference<ImageView>> list = ytThumbWaiters.get(videoId);
            if (list == null) {
                list = new ArrayList<>();
                ytThumbWaiters.put(videoId, list);
            }
            list.add(new java.lang.ref.WeakReference<>(targetImg));
        }
        if (!ytThumbInFlight.add(videoId)) return;
        thumbExecutor.execute(() -> {
            Bitmap raw = null;
            Bitmap sqRounded = null;
            try {
                raw = loadThumbBitmap(videoId);
                if (raw != null) {
                    sqRounded = CarPlayIcons.createCenterSquareRoundedBitmap(
                            raw, CarPlayIcons.dp(MainActivity.this, 6));
                    if (sqRounded != null) ytThumbCache.put("sq_" + videoId, sqRounded);
                }
            } catch (Throwable ignored) {
                // Rớt mạng hoặc thiếu RAM: để trống, lần hiện danh sách sau nạp lại.
            } finally {
                ytThumbInFlight.remove(videoId);
            }
            final Bitmap finalRaw = raw;
            final Bitmap finalSq = sqRounded != null ? sqRounded : raw;
            mainHandler.post(() -> {
                List<java.lang.ref.WeakReference<ImageView>> waiters = ytThumbWaiters.remove(videoId);
                if (isFinishing()) return;
                if (finalRaw == null) {
                    mainHandler.postDelayed(() -> {
                        if (videoId.equals(lastArtworkLoadedVideoId)) lastArtworkLoadedVideoId = "";
                    }, 15_000L); // bài đang phát vẫn thiếu ảnh bìa: lúc sau có mạng thì nạp lại
                    return;
                }
                if (waiters != null) {
                    for (java.lang.ref.WeakReference<ImageView> ref : waiters) {
                        ImageView iv = ref.get();
                        if (iv != null && videoId.equals(iv.getTag())) {
                            iv.setImageBitmap(finalSq);
                        }
                    }
                }
                if (videoId.equals(YouTubeResolver.extractVideoId(activeWebVideoId))) {
                    ytThumbCache.put("raw_" + videoId, finalRaw);
                    if (vinylAudioStage != null) vinylAudioStage.setArtworkBitmap(finalRaw);
                    if (vinylRightSolo != null) vinylRightSolo.setArtworkBitmap(finalRaw);
                    showMapMusicCover(finalSq);
                }
            });
        });
    }

    private Bitmap loadThumbBitmap(String videoId) throws java.io.IOException {
        ThumbDiskCache disk = thumbDiskCache;
        byte[] saved = disk != null ? disk.read(videoId) : null;
        Bitmap bmp = decodeThumb(saved);
        if (bmp != null) return bmp;
        if (saved != null) disk.remove(videoId); // tệp hỏng
        OkHttpClient http = sharedHttpClient;
        if (http == null) return null;
        Request req = new Request.Builder().url("https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg").build();
        try (Response resp = http.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) return null;
            byte[] bytes = resp.body().bytes();
            bmp = decodeThumb(bytes);
            if (bmp != null && disk != null) disk.write(videoId, bytes);
            return bmp;
        }
    }

    private static Bitmap decodeThumb(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.RGB_565; // ảnh JPEG không có nền trong suốt, đỡ một nửa RAM
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
    }

    private void replayCurrentTrackWithNewMode() {
        if (activeWebVideoId != null && !activeWebVideoId.isEmpty()) {
            resolveAndPlay(activeWebVideoId, currentTrackTitle, currentTrackSub, currentPlayIndex);
        } else if (currentPlayIndex >= 0 && currentPlayIndex < currentResults.size()) {
            YouTubeResolver.SearchItem cur = currentResults.get(currentPlayIndex);
            resolveAndPlay(cur.videoId, cur.title, cur.author, currentPlayIndex);
        } else {
            updateAdjustmentButtonsUi();
            updateAudioStageUi();
        }
    }

    private YouTubeResolver.SearchItem findKnownSearchItemForVideo(String vid) {
        if (vid == null || vid.isEmpty()) return null;
        @SuppressWarnings("unchecked")
        List<YouTubeResolver.SearchItem>[] pools = new List[]{
                currentResults, ytHomeLoadedItems, welcomeFeedItems, openChannelVideos, playedTrackHistory
        };
        for (List<YouTubeResolver.SearchItem> pool : pools) {
            if (pool == null) continue;
            for (int i = pool.size() - 1; i >= 0; i--) {
                YouTubeResolver.SearchItem it = pool.get(i);
                if (it != null && vid.equals(YouTubeResolver.extractVideoId(it.videoId))) {
                    if ((it.durationText != null && !it.durationText.isEmpty())
                            || (it.viewCountText != null && !it.viewCountText.isEmpty())
                            || (it.publishedText != null && !it.publishedText.isEmpty())) {
                        return it;
                    }
                }
            }
        }
        return null;
    }

    private void updateActivePlayedTrackDurationIfMissing(long durMs) {
        if (durMs <= 0L || playedTrackHistory.isEmpty()) return;
        String activeVid = YouTubeResolver.extractVideoId(activeWebVideoId);
        if (activeVid == null || activeVid.isEmpty()) return;
        String formatted = formatDurationMs(durMs);
        if (formatted.isEmpty() || "00:00".equals(formatted)) return;
        boolean changed = false;
        for (int i = playedTrackHistory.size() - 1; i >= 0; i--) {
            YouTubeResolver.SearchItem old = playedTrackHistory.get(i);
            if (old != null && activeVid.equals(YouTubeResolver.extractVideoId(old.videoId))) {
                if (old.durationText == null || old.durationText.trim().isEmpty()) {
                    playedTrackHistory.set(i, new YouTubeResolver.SearchItem(
                            old.videoId, old.title, old.author, formatted,
                            old.publishedText, old.channelId, old.viewCountText));
                    changed = true;
                }
                break;
            }
        }
        if (changed) {
            savePlayHistoryPrefs();
            if (layoutIdleWelcome != null && layoutIdleWelcome.getVisibility() == View.VISIBLE
                    && (activeYtNavTab == YT_NAV_HISTORY || (activeYtNavTab == YT_NAV_HOME && ytHomeLoadedItems.isEmpty()))) {
                renderWelcomePlayedFeed();
            }
            if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE
                    && activeSearchPanelTab == HISTORY_TAB_PLAYED) {
                refreshSearchPanelList();
            }
        }
    }

    private void recordTrackPlayed(String videoId, String title, String author) {
        String cleanVid = YouTubeResolver.extractVideoId(videoId);
        if (cleanVid == null || cleanVid.isEmpty()) cleanVid = videoId;
        if (cleanVid == null || cleanVid.isEmpty()) return;
        recentPlayedVideoIds.remove(cleanVid);
        recentPlayedVideoIds.add(cleanVid);
        while (recentPlayedVideoIds.size() > 40) {
            recentPlayedVideoIds.remove(0);
        }
        YouTubeResolver.SearchItem known = findKnownSearchItemForVideo(cleanVid);
        if (!playedTrackHistory.isEmpty()) {
            YouTubeResolver.SearchItem last = playedTrackHistory.get(playedTrackHistory.size() - 1);
            if (cleanVid.equals(last.videoId)) return;
        }
        for (int i = playedTrackHistory.size() - 1; i >= 0; i--) {
            if (cleanVid.equals(playedTrackHistory.get(i).videoId)) {
                playedTrackHistory.remove(i);
            }
        }
        String safeTitle = (title != null && !title.isEmpty()) ? title : ("YouTube • " + cleanVid);
        String safeAuthor = (author != null && !author.isEmpty()) ? author : "YouTube";
        String knownChannelId = findKnownChannelIdForVideo(cleanVid);
        String knownDur = (known != null && known.durationText != null) ? known.durationText.trim() : "";
        if (knownDur.isEmpty()) {
            long actDur = getActiveDurationMs();
            if (actDur > 0L) knownDur = formatDurationMs(actDur);
        }
        String knownPub = (known != null && known.publishedText != null && !known.publishedText.trim().isEmpty())
                ? known.publishedText.trim() : "Đã nghe";
        String knownViews = (known != null && known.viewCountText != null) ? known.viewCountText.trim() : "";
        playedTrackHistory.add(new YouTubeResolver.SearchItem(
                cleanVid, safeTitle, safeAuthor, knownDur, knownPub, knownChannelId, knownViews));
        while (playedTrackHistory.size() > 30) {
            playedTrackHistory.remove(0);
        }
        ytHomeFeedDirty = true;
        if (ytLibrary != null) {
            ytLibrary.recordRecentChannel(knownChannelId, safeAuthor, cleanVid);
        }
        savePlayHistoryPrefs();
        renderWelcomePlayedFeed();
        updateShowResultsButtonState();
        if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE
                && activeSearchPanelTab == HISTORY_TAB_PLAYED) {
            refreshSearchPanelList();
        }
    }

    private List<Integer> findUnplayedCandidateIndices(List<YouTubeResolver.SearchItem> items, String currentVid) {
        List<Integer> distinct = new ArrayList<>();
        List<Integer> similar = new ArrayList<>();
        if (items == null) return distinct;
        String curPrefix = currentTrackTitle != null ? currentTrackTitle.trim().toLowerCase(Locale.ROOT) : "";
        if (curPrefix.length() > 16) curPrefix = curPrefix.substring(0, 16);
        for (int i = 0; i < items.size(); i++) {
            YouTubeResolver.SearchItem it = items.get(i);
            if (it == null || it.videoId == null || it.videoId.isEmpty()) continue;
            if (currentVid != null && currentVid.equals(it.videoId)) continue;
            if (!recentPlayedVideoIds.contains(it.videoId)) {
                String candTitle = it.title != null ? it.title.trim().toLowerCase(Locale.ROOT) : "";
                if (!curPrefix.isEmpty() && curPrefix.length() >= 8 && candTitle.startsWith(curPrefix)) {
                    similar.add(i);
                } else {
                    distinct.add(i);
                }
            }
        }
        return !distinct.isEmpty() ? distinct : similar;
    }

    /** @return bài nên phát sau bài hiện tại, hoặc -1 nếu nghe hết danh sách rồi và phải tìm bài liên quan */
    private int chooseNextIndex(String curVid) {
        List<Integer> unplayed = findUnplayedCandidateIndices(currentResults, curVid);
        if (preferRelatedRadioNext || currentResults.size() <= 1 || unplayed.isEmpty()) return -1;
        if (randomNextEnabled) return unplayed.get(shuffleRandom.nextInt(unplayed.size()));
        for (int idx : unplayed) {
            if (idx > currentPlayIndex) return idx;
        }
        return unplayed.get(0);
    }

    /** @return vị trí hiện tại trong danh sách của bài đã lấy sẵn link, hoặc -1 nếu không còn dùng được */
    private int plannedNextIndex(String curVid) {
        if (preferRelatedRadioNext || plannedNextVideoId.isEmpty() || plannedNextVideoId.equals(curVid)
                || recentPlayedVideoIds.contains(plannedNextVideoId)) {
            return -1;
        }
        for (int i = 0; i < currentResults.size(); i++) {
            if (plannedNextVideoId.equals(currentResults.get(i).videoId)) return i;
        }
        return -1;
    }

    private void changeRandomNext(boolean enabled) {
        randomNextEnabled = enabled;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(KEY_RANDOM_NEXT, enabled).apply();
        plannedNextVideoId = ""; // bài đã chọn sẵn không còn đúng kiểu nữa, chọn lại
        if (trackConfirmedAdvancing) scheduleNextTrackPrewarm();
        updateAudioStageUi();
    }

    private void playNextTrackOrRandomRelated(boolean userTriggered, final int expectedSeq) {
        if (!userTriggered && expectedSeq != requestSeq) return;
        if (userTriggered) {
            consecutiveFailedTracks = 0;
        }
        if (playingLocalPlaylist && !localMediaItems.isEmpty()) {
            int n = localMediaItems.size();
            int nextIdx;
            if (n > 1 && randomNextEnabled) {
                int alt = shuffleRandom.nextInt(n);
                nextIdx = (alt == currentLocalIndex) ? ((alt + 1) % n) : alt;
            } else {
                nextIdx = (currentLocalIndex + 1) % n;
            }
            playLocalMediaItem(nextIdx, localMediaItems);
            return;
        }
        final String curVid = activeWebVideoId;
        if (curVid != null && !curVid.isEmpty() && !recentPlayedVideoIds.contains(curVid)) {
            recentPlayedVideoIds.add(curVid);
        }

        if (currentResults.isEmpty() && (curVid == null || curVid.isEmpty())) {
            if (userTriggered) {
                quickPlayKeyword("nhac tre remix hay nhat");
            }
            return;
        }

        if (queuedNextVideoId != null && !queuedNextVideoId.isEmpty() && !currentResults.isEmpty()) {
            String targetQueued = queuedNextVideoId;
            queuedNextVideoId = "";
            for (int i = 0; i < currentResults.size(); i++) {
                String candVid = YouTubeResolver.extractVideoId(currentResults.get(i).videoId);
                if (targetQueued.equals(candVid)) {
                    tryPlayListFromIndex(currentResults, i, requestSeq);
                    return;
                }
            }
        }

        int next = plannedNextIndex(curVid);
        if (next < 0) next = chooseNextIndex(curVid);
        if (next >= 0) {
            tryPlayListFromIndex(currentResults, next, requestSeq);
            return;
        }
        if (curVid != null && !curVid.isEmpty()) {
            loadRelatedRadioAndPlayNext(curVid, currentTrackTitle, expectedSeq);
            return;
        }

        if (currentResults.size() > 1) {
            int nextIdx;
            if (randomNextEnabled) {
                int alt = shuffleRandom.nextInt(currentResults.size());
                nextIdx = (alt == currentPlayIndex) ? ((alt + 1) % currentResults.size()) : alt;
            } else {
                nextIdx = (currentPlayIndex + 1) % currentResults.size();
            }
            tryPlayListFromIndex(currentResults, nextIdx, requestSeq);
        } else {
            dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
            updateAudioStageUi();
        }
    }

    private void loadRelatedRadioAndPlayNext(final String seedVid, final String fallbackTitle, final int baseSeq) {
        final int fetchSeq = beginNewRequest();
        fetchRelatedAndPlay(seedVid, fallbackTitle, baseSeq, fetchSeq);
        setLoadingState("Đang tìm bài ngẫu nhiên liên quan...");
    }

    private void fetchRelatedAndPlay(
            final String seedVid, final String fallbackTitle, final int baseSeq, final int fetchSeq) {
        startAsking(fetchSeq, false);
        ytResolver.fetchRelatedTracks(seedVid, fallbackTitle, new YouTubeResolver.SearchCallback() {
            @Override
            public void onSuccess(List<YouTubeResolver.SearchItem> items) {
                if (!gotAnswer(fetchSeq)) return;
                if (items != null && !items.isEmpty()) {
                    currentResults.clear();
                    currentResults.addAll(items);
                    updateShowResultsButtonState();
                    if (activeSearchPanelTab == HISTORY_TAB_RESULTS) {
                        refreshSearchPanelList();
                    }
                    txtResultsHeader.setText("Ngẫu nhiên liên quan (" + items.size() + " bài)");
                    preferRelatedRadioNext = false;

                    List<Integer> unplayed = findUnplayedCandidateIndices(currentResults, seedVid);
                    int pickIdx;
                    if (!unplayed.isEmpty()) {
                        pickIdx = randomNextEnabled
                                ? unplayed.get(shuffleRandom.nextInt(unplayed.size()))
                                : unplayed.get(0);
                    } else {
                        pickIdx = randomNextEnabled ? shuffleRandom.nextInt(currentResults.size()) : 0;
                    }
                    YouTubeResolver.SearchItem picked = currentResults.get(pickIdx);
                    Toast.makeText(MainActivity.this, "Đang chuyển: " + picked.title, Toast.LENGTH_SHORT).show();
                    tryPlayListFromIndex(currentResults, pickIdx, fetchSeq);
                    return;
                }
                fallbackNextWithoutRelated(fetchSeq, baseSeq);
            }

            @Override
            public void onError(String message) {
                if (!gotAnswer(fetchSeq)) return;
                if (AudioErrorText.isWorthWaiting(message)) {
                    int attempt = retryLater(ytReconnect, message, () -> {
                        if (fetchSeq == requestSeq && !isFinishing()) {
                            fetchRelatedAndPlay(seedVid, fallbackTitle, baseSeq, fetchSeq);
                        }
                    });
                    if (attempt > 0) {
                        showReconnectStatus(message, attempt, "tìm bài tiếp");
                        return;
                    }
                }
                fallbackNextWithoutRelated(fetchSeq, baseSeq);
            }
        });
    }

    private void fallbackNextWithoutRelated(int expectedSeq, int ignored) {
        if (currentResults.size() > 1) {
            int nextIdx;
            if (randomNextEnabled) {
                int alt = shuffleRandom.nextInt(currentResults.size());
                nextIdx = (alt == currentPlayIndex) ? ((alt + 1) % currentResults.size()) : alt;
            } else {
                nextIdx = (currentPlayIndex + 1) % currentResults.size();
            }
            tryPlayListFromIndex(currentResults, nextIdx, expectedSeq);
        } else {
            setErrorState("Hết bài — chưa lấy được bài tiếp theo");
        }
    }

    private void playPrevTrackFromHistory() {
        if (playingLocalPlaylist && !localMediaItems.isEmpty()) {
            int n = localMediaItems.size();
            int prevIdx = currentLocalIndex > 0 ? currentLocalIndex - 1 : n - 1;
            playLocalMediaItem(prevIdx, localMediaItems);
            return;
        }
        // Bài đang tải chưa được ghi vào danh sách đã nghe, lúc đó bài cuối danh sách chính là bài trước nó.
        boolean currentIsRecorded = !isLoadingAnotherTrack();
        if (playedTrackHistory.size() >= (currentIsRecorded ? 2 : 1)) {
            if (currentIsRecorded) playedTrackHistory.remove(playedTrackHistory.size() - 1);
            YouTubeResolver.SearchItem prev = playedTrackHistory.remove(playedTrackHistory.size() - 1);
            int idxInList = -1;
            for (int i = 0; i < currentResults.size(); i++) {
                if (prev.videoId.equals(currentResults.get(i).videoId)) {
                    idxInList = i;
                    break;
                }
            }
            resolveAndPlay(prev.videoId, prev.title, prev.author, idxInList);
            return;
        }
        if (!currentResults.isEmpty()) {
            int prevIdx = currentPlayIndex > 0 ? currentPlayIndex - 1 : currentResults.size() - 1;
            YouTubeResolver.SearchItem prevItem = currentResults.get(prevIdx);
            resolveAndPlay(prevItem.videoId, prevItem.title, prevItem.author, prevIdx);
        } else {
            Toast.makeText(this, "Chưa có bài trước đó", Toast.LENGTH_SHORT).show();
        }
    }

    private float getCurrentMixedVolume() {
        return bluetoothAudioMixHelper != null ? bluetoothAudioMixHelper.getCurrentMixedVolume() : 1.0f;
    }

    private void applyCurrentMixedVolumeToPlayer() {
        if (player != null) {
            try {
                player.setVolume(getCurrentMixedVolume());
            } catch (Exception ignored) {
            }
        }
    }

    private final AudioManager.OnAudioFocusChangeListener mediaAudioFocusListener = focusChange -> {
        if (bluetoothAudioMixHelper != null) {
            bluetoothAudioMixHelper.onAudioFocusChange(focusChange, btParallelAudioEnabled);
        }
        if (focusChange == AudioManager.AUDIOFOCUS_GAIN) {
            audioFocusGranted = true;
        } else if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
            audioFocusGranted = false;
            if (BluetoothAudioMixHelper.shouldPauseOnPermanentFocusLoss(btParallelAudioEnabled)) {
                pauseActivePlayback();
            }
        }
    };

    private void setActiveMediaVolume(float volume) {
        if (player != null) {
            try {
                player.setVolume(volume);
            } catch (Exception ignored) {
            }
        }
        if (webEngineActive) {
            if (webFallbackMobileMode) {
                evalWebJs("window.__carTargetVolume=" + volume
                        + ";var v=document.querySelector('video');if(v){v.volume=" + volume + ";}");
            } else {
                int pct = Math.max(0, Math.min(100, Math.round(volume * 100f)));
                evalWebJs("try{if(window.ytPlayer&&ytPlayer.setVolume)ytPlayer.setVolume(" + pct + ");}catch(e){}"
                        + "var v=document.querySelector('video');if(v){v.volume=" + volume + ";}");
            }
        }
    }

    private void pauseActivePlayback() {
        if (webEngineActive) {
            webIsPlaying = false;
            webUserPaused = true;
            evalWebJs(webFallbackMobileMode
                    ? "window.__carUserPaused=true;var v=document.querySelector('video');if(v){v.pause();}"
                    : "ytPause();");
        } else if (player != null) {
            player.pause();
        }
        stopWaitingForNetwork();
        releaseAudioFocusOnly();
        updateNowPlayingUi();
        updateMediaSessionState();
    }

    /** Người dùng tạm dừng hoặc chuyển sang app khác: có mạng lại hay bài đang tải về tới cũng không tự phát lên nữa. */
    private void stopWaitingForNetwork() {
        final boolean asking = isAskingYouTube();
        final String chosenVid = YouTubeResolver.extractVideoId(activeWebVideoId);
        if (asking && chosenVid != null && isLoadingAnotherTrack()) rememberCurrentTrack(chosenVid);
        final PendingTrack track = pendingTrack;
        if (track == null && youTubeReadyAction == null && !asking) return;
        beginNewRequest();
        pendingTrack = track;
        playbackNotice = "";
        progressVideo.setVisibility(View.GONE);
        txtVideoStatus.setText(track != null ? "Đã tạm dừng. Bấm nút phát để nghe tiếp" : "Đã tạm dừng");
    }

    @SuppressWarnings("deprecation")
    private void initSteeringWheelSessionOnly() {
        if (mediaButtonComponent == null) {
            mediaButtonComponent = new ComponentName(this, MediaButtonReceiver.class);
        }
        MediaButtonReceiver.setActiveHandler(this::handleHardwareMediaKey);
        if (audioManager != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            try {
                audioManager.registerMediaButtonEventReceiver(mediaButtonComponent);
            } catch (Exception ignored) {
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && mediaSessionBridge == null) {
            try {
                mediaSessionBridge = new MediaSessionLollipopBridge(
                        this, mainHandler, mediaButtonComponent, this::handleHardwareMediaKey);
            } catch (Throwable ignored) {
                mediaSessionBridge = null;
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void claimSteeringWheelMediaFocus() {
        initSteeringWheelSessionOnly();
        if (!BluetoothAudioMixHelper.shouldClaimExclusiveAudioFocus(btParallelAudioEnabled)) {
            releaseAudioFocusOnly();
            return;
        }
        if (audioManager != null) {
            try {
                int res = audioManager.requestAudioFocus(
                        mediaAudioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
                audioFocusGranted = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            } catch (Exception ignored) {
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void releaseAudioFocusOnly() {
        if (audioManager != null && audioFocusGranted) {
            try {
                audioManager.abandonAudioFocus(mediaAudioFocusListener);
            } catch (Exception ignored) {
            }
            audioFocusGranted = false;
        }
    }

    @SuppressWarnings("deprecation")
    private void releaseSteeringWheelMediaFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && mediaSessionBridge != null) {
            try {
                ((MediaSessionLollipopBridge) mediaSessionBridge).release();
            } catch (Throwable ignored) {
            }
            mediaSessionBridge = null;
        }
        if (audioManager != null) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP && mediaButtonComponent != null) {
                try {
                    audioManager.unregisterMediaButtonEventReceiver(mediaButtonComponent);
                } catch (Exception ignored) {
                }
            }
            try {
                audioManager.abandonAudioFocus(mediaAudioFocusListener);
            } catch (Exception ignored) {
            }
            audioFocusGranted = false;
        }
    }

    private void updateMediaSessionState() {
        boolean playing = isAnyPlaying();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && mediaSessionBridge != null) {
            try {
                ((MediaSessionLollipopBridge) mediaSessionBridge).updatePlayback(
                        currentTrackTitle, currentTrackSub, playing,
                        getActivePositionMs(), getActiveDurationMs());
            } catch (Throwable ignored) {
            }
        }
        syncBackgroundAudioService(playing);
    }

    /** Đang chờ mạng để phát tiếp thì vẫn giữ: nếu không, máy ít RAM có thể dọn mất app và nhạc không tự trở lại. */
    private void syncBackgroundAudioService(boolean playing) {
        BackgroundAudioService.syncPlayback(
                this,
                isMusicWanted() && backgroundAudioEnabled,
                playing,
                currentTrackTitle,
                currentTrackSub,
                btParallelAudioEnabled);
    }

    private void handleHardwareMediaKey(int keyCode) {
        long now = android.os.SystemClock.uptimeMillis();
        if (keyCode == lastMediaKeyCode && (now - lastMediaKeyTimeMs) < 220L) {
            return;
        }
        lastMediaKeyCode = keyCode;
        lastMediaKeyTimeMs = now;

        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                showSeekBadge("⏭ Bài tiếp");
                handleRemoteAction("next");
                break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                showSeekBadge("⏮ Bài trước");
                handleRemoteAction("prev");
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
                handleRemoteAction("toggle");
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                claimSteeringWheelMediaFocus();
                if (!trackConfirmedAdvancing) {
                    trackPlayRequestedMs = System.currentTimeMillis();
                }
                if (webEngineActive) {
                    webIsPlaying = true;
                    webUserPaused = false;
                    if (webFallbackMobileMode) {
                        evalWebJs("var v=document.querySelector('video');if(v){window.__carUserPaused=false;v.play().catch(function(){});}");
                    } else {
                        evalWebJs("ytPlay();");
                    }
                } else if (!resumePendingTrackNow()) {
                    startOrResumePlayer();
                }
                updateNowPlayingUi();
                updateMediaSessionState();
                break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP:
                pauseActivePlayback();
                break;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                seekActivePlaybackBy(15000L);
                showSeekBadge("+15s ↻");
                break;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                handleRemoteAction("rew");
                showSeekBadge("↺ -15s");
                break;
            default:
                break;
        }
    }

    private void seekActivePlaybackBy(long deltaMs) {
        if (webEngineActive) {
            long sec = deltaMs / 1000L;
            if (webFallbackMobileMode) {
                evalWebJs("var v=document.querySelector('video');if(v){v.currentTime=Math.max(0,v.currentTime+(" + sec + "));}");
            } else {
                evalWebJs("ytSeekBy(" + sec + ");");
            }
        } else if (player != null) {
            long dur = player.getDuration() > 0 ? player.getDuration() : Long.MAX_VALUE;
            long target = Math.max(0L, Math.min(dur, player.getCurrentPosition() + deltaMs));
            player.seekTo(target);
        }
        updateNowPlayingUi();
        updateMediaSessionState();
        refreshRemoteSnapshot();
    }

    private void seekActivePlaybackToMs(long targetMs) {
        long safeTarget = Math.max(0L, targetMs);
        if (webEngineActive) {
            long deltaSec = (safeTarget - Math.max(0L, webPositionMs)) / 1000L;
            if (webFallbackMobileMode) {
                evalWebJs("var v=document.querySelector('video');if(v){v.currentTime=" + (safeTarget / 1000L) + ";}");
            } else {
                evalWebJs("ytSeekBy(" + deltaSec + ");");
            }
            webPositionMs = safeTarget;
        } else if (player != null) {
            long dur = player.getDuration() > 0 ? player.getDuration() : Long.MAX_VALUE;
            safeTarget = Math.min(dur, safeTarget);
            player.seekTo(safeTarget);
        }
        updateNowPlayingUi();
        updateMediaSessionState();
        refreshRemoteSnapshot();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event != null) {
            int code = event.getKeyCode();
            boolean directMedia = MediaButtonReceiver.isHandledMediaKey(code);
            boolean notTyping = !(getCurrentFocus() instanceof EditText);
            boolean canUseAltSwc = notTyping && (code == KeyEvent.KEYCODE_CHANNEL_UP
                    || code == KeyEvent.KEYCODE_CHANNEL_DOWN
                    || code == KeyEvent.KEYCODE_PAGE_UP
                    || code == KeyEvent.KEYCODE_PAGE_DOWN);
            if (directMedia || canUseAltSwc) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    int normalized = code;
                    if (code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_PAGE_UP) {
                        normalized = KeyEvent.KEYCODE_MEDIA_NEXT;
                    } else if (code == KeyEvent.KEYCODE_CHANNEL_DOWN || code == KeyEvent.KEYCODE_PAGE_DOWN) {
                        normalized = KeyEvent.KEYCODE_MEDIA_PREVIOUS;
                    }
                    handleHardwareMediaKey(normalized);
                }
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @TargetApi(Build.VERSION_CODES.LOLLIPOP)
    private static final class MediaSessionLollipopBridge {
        private final MediaSession session;

        MediaSessionLollipopBridge(
                Context context,
                final Handler handler,
                ComponentName mbrComponent,
                final MediaButtonReceiver.MediaKeyHandler keyHandler) {
            session = new MediaSession(context.getApplicationContext(), "CarKitKatLauncher");
            session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                    | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
            try {
                Intent mbrIntent = new Intent(Intent.ACTION_MEDIA_BUTTON);
                mbrIntent.setComponent(mbrComponent);
                mbrIntent.setPackage(context.getPackageName());
                PendingIntent pi = PendingIntent.getBroadcast(
                        context.getApplicationContext(), 0, mbrIntent, PendingIntent.FLAG_UPDATE_CURRENT);
                session.setMediaButtonReceiver(pi);
            } catch (Exception ignored) {
            }
            session.setCallback(new MediaSession.Callback() {
                @Override
                public boolean onMediaButtonEvent(Intent mediaButtonIntent) {
                    if (mediaButtonIntent != null
                            && Intent.ACTION_MEDIA_BUTTON.equals(mediaButtonIntent.getAction())) {
                        KeyEvent ev = mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                        if (ev != null && MediaButtonReceiver.isHandledMediaKey(ev.getKeyCode())) {
                            if (ev.getAction() == KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0) {
                                final int code = ev.getKeyCode();
                                handler.post(() -> keyHandler.onMediaKey(code));
                            }
                            return true;
                        }
                    }
                    return super.onMediaButtonEvent(mediaButtonIntent);
                }

                @Override
                public void onPlay() {
                    handler.post(() -> keyHandler.onMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY));
                }

                @Override
                public void onPause() {
                    handler.post(() -> keyHandler.onMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE));
                }

                @Override
                public void onStop() {
                    handler.post(() -> keyHandler.onMediaKey(KeyEvent.KEYCODE_MEDIA_STOP));
                }

                @Override
                public void onSkipToNext() {
                    handler.post(() -> keyHandler.onMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT));
                }

                @Override
                public void onSkipToPrevious() {
                    handler.post(() -> keyHandler.onMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
                }

                @Override
                public void onFastForward() {
                    handler.post(() -> keyHandler.onMediaKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD));
                }

                @Override
                public void onRewind() {
                    handler.post(() -> keyHandler.onMediaKey(KeyEvent.KEYCODE_MEDIA_REWIND));
                }
            }, handler);
            session.setActive(true);
        }

        void updatePlayback(String title, String artist, boolean playing, long posMs, long durMs) {
            long actions = PlaybackState.ACTION_PLAY
                    | PlaybackState.ACTION_PAUSE
                    | PlaybackState.ACTION_PLAY_PAUSE
                    | PlaybackState.ACTION_SKIP_TO_NEXT
                    | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    | PlaybackState.ACTION_STOP
                    | PlaybackState.ACTION_FAST_FORWARD
                    | PlaybackState.ACTION_REWIND;
            PlaybackState state = new PlaybackState.Builder()
                    .setActions(actions)
                    .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                            Math.max(0L, posMs), 1.0f)
                    .build();
            session.setPlaybackState(state);

            MediaMetadata.Builder meta = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title != null ? title : "YouTube CarPlay")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, artist != null ? artist : "YouTube");
            if (durMs > 0L) {
                meta.putLong(MediaMetadata.METADATA_KEY_DURATION, durMs);
            }
            session.setMetadata(meta.build());
        }

        void release() {
            session.setActive(false);
            session.release();
        }
    }

    private interface ChoiceIndexListener {
        void onChosen(int index);
    }

    private void showDarkChoiceDialog(String title, String[] items, int checkedIndex, final ChoiceIndexListener listener) {
        if (isFinishing()) return;
        int pad = CarPlayIcons.dp(this, 14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF151926);
        bg.setCornerRadius(CarPlayIcons.dp(this, 14));
        bg.setStroke(CarPlayIcons.dp(this, 1), 0x33FFFFFF);
        root.setBackgroundDrawable(bg);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(0xFFFFFFFF);
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        tvTitle.setPadding(CarPlayIcons.dp(this, 6), 0, 0, CarPlayIcons.dp(this, 10));
        root.addView(tvTitle);

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .create();
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d -> enableImmersiveMode());

        int rowH = CarPlayIcons.dp(this, 48);
        int gap = CarPlayIcons.dp(this, 7);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            boolean active = (i == checkedIndex);
            TextView row = new TextView(this);
            row.setText((active ? "✓  " : "    ") + items[i]);
            row.setTextColor(active ? 0xFF64D2FF : 0xFFE5E5EA);
            row.setTextSize(15f);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(CarPlayIcons.dp(this, 12), 0, CarPlayIcons.dp(this, 12), 0);

            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(active ? 0x2664D2FF : 0x12FFFFFF);
            rowBg.setCornerRadius(CarPlayIcons.dp(this, 10));
            row.setBackgroundDrawable(rowBg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowH);
            if (i > 0) lp.topMargin = gap;
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                listener.onChosen(idx);
            });
            list.addView(row);
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }
    }

    private void showYouTubeSettingsMenu() {
        String[] menu = new String[]{
                randomNextEnabled ? "Hết bài: Tự chuyển ngẫu nhiên (BẬT)" : "Hết bài: Phát kế tiếp (TẮT)",
                "Tùy chỉnh bảng bên phải (2 tab / Từng tab / Tắt hết)",
                "Chẩn đoán: vì sao không nghe được nhạc, app giật ở đâu"
        };
        showDarkChoiceDialog("Điều chỉnh phát nhạc & Giao diện", menu, -1, idx -> {
            if (idx == 0) {
                changeRandomNext(!randomNextEnabled);
                Toast.makeText(this,
                        randomNextEnabled ? "Đã bật: Tự chuyển bài ngẫu nhiên" : "Đã chuyển: Phát tuần tự",
                        Toast.LENGTH_SHORT).show();
            } else if (idx == 1) {
                showRightPanelControlDialog();
            } else if (idx == 2) {
                showDiagnostics();
            }
        });
    }

    private void showDiagnostics() {
        if (isFinishing()) return;
        String version = "";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = "bản " + info.versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            // App đang chạy thì chắc chắn có trong máy.
        }
        DiagnosticsDialog.show(this, version, ytResolver, this::enableImmersiveMode, () -> checkForUpdate(true));
    }

    private void showCompatDecoderPickerDialog() {
        saveAudioOnlyPreference(true);
        Toast.makeText(this, "Đang chạy chế độ Chỉ phát nhạc (Audio-Only)", Toast.LENGTH_SHORT).show();
    }

    private void showQualityPickerDialog() {
        saveAudioOnlyPreference(true);
        Toast.makeText(this, "Chế độ Chỉ phát nhạc (Audio)", Toast.LENGTH_SHORT).show();
    }

    private void savePreferredQuality(int height) {
        preferredQualityHeight = height;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_PREFERRED_QUALITY_H, height)
                .apply();
    }

    private void switchActiveQuality(YouTubeResolver.QualityOption chosen, boolean isAuto) {
        if (chosen == null || currentStreamResult == null || player == null || webEngineActive) {
            updateAdjustmentButtonsUi();
            return;
        }
        currentActiveQualityLabel = chosen.label;
        if (chosen.videoUrl.equals(currentActiveVideoUrl)) {
            updateAdjustmentButtonsUi();
            Toast.makeText(this, "Chất lượng: " + (isAuto ? ("Tự động (" + chosen.label + ")") : chosen.label), Toast.LENGTH_SHORT).show();
            return;
        }
        long resumePosMs = Math.max(0L, player.getCurrentPosition());
        boolean wasPlaying = player.getPlayWhenReady();
        currentActiveVideoUrl = chosen.videoUrl;
        updateAdjustmentButtonsUi();

        MediaSource source = buildMediaSource(chosen.videoUrl, currentStreamResult.audioUrl, false);
        progressVideo.setVisibility(View.VISIBLE);
        dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
        player.setMediaSource(source);
        player.seekTo(resumePosMs);
        player.prepare();
        player.setPlayWhenReady(wasPlaying);
        applyExoQualityAndSpeed();
        Toast.makeText(this, "Đã chuyển sang " + currentActiveQualityLabel, Toast.LENGTH_SHORT).show();
    }

    private void cycleAspectRatio() {
        resizeModeIndex = (resizeModeIndex + 1) % ASPECT_MODES.length;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_RESIZE_MODE_IDX, resizeModeIndex)
                .apply();
        if (playerView != null) {
            playerView.setResizeMode(ASPECT_MODES[resizeModeIndex]);
        }
        if (playerViewTexture != null) {
            playerViewTexture.setResizeMode(ASPECT_MODES[resizeModeIndex]);
        }
        updateAdjustmentButtonsUi();
        Toast.makeText(this, "Khung hình: " + ASPECT_LABELS[resizeModeIndex], Toast.LENGTH_SHORT).show();
    }

    private void setLoadingState(String message) {
        if (!ytReconnect.isWaiting()) playbackNotice = "";
        hideAllYouTubeVideoSurfaces();
        layoutIdleWelcome.setVisibility(View.GONE);
        txtVideoStatus.setText(message);
        progressVideo.setVisibility(View.VISIBLE);
        dotVideo.setBackgroundResource(R.drawable.bg_dot_amber);
        if (!playingLocalPlaylist) {
            updateAudioStageUi();
        }
        updateYouTubeTopBarReturnHomeUi();
    }

    private void setErrorState(String message) {
        playbackNotice = message;
        hideAllYouTubeVideoSurfaces();
        txtVideoStatus.setText(message);
        progressVideo.setVisibility(View.GONE);
        dotVideo.setBackgroundResource(R.drawable.bg_dot_red);
        if (!hasActiveTrackLoaded()
                && (layoutSearchResults == null || layoutSearchResults.getVisibility() != View.VISIBLE)) {
            if (layoutAudioStage != null) {
                layoutAudioStage.setVisibility(View.GONE);
            }
            if (layoutIdleWelcome != null) {
                layoutIdleWelcome.setVisibility(View.VISIBLE);
            }
        } else {
            updateAudioStageUi();
        }
        updateYouTubeTopBarReturnHomeUi();
        updateNowPlayingUi();
    }

    private void setFullscreen(boolean fullscreen) {
        if (fullscreen && isShowingAppGrid) {
            showAppGridPage(false);
        }
        isFullscreen = fullscreen;
        if (dockPanel != null) dockPanel.setVisibility(View.VISIBLE);
        if (dockResizeHandle != null) dockResizeHandle.setVisibility(View.VISIBLE);
        if (searchBar != null) {
            searchBar.setVisibility(fullscreen ? View.GONE : View.VISIBLE);
        }
        if (btnMapFullscreen != null) {
            btnMapFullscreen.setImageDrawable(fullscreen ? iconFsExit : iconFsEnter);
        }
        if (layoutMediaTopBar != null) {
            layoutMediaTopBar.setVisibility((fullscreen && (isRouteExpanded || dualAppMode)) ? View.GONE : View.VISIBLE);
        }
        applyRightPanelVisibility(false);
        syncDashboardDualLayout(false);
        updateRightPanelToggleButtonUi();
        updateMapChromeButtons();
        updateYouTubeGridColumnsDeferred();
        if ((isRouteExpanded || dualAppMode) && layoutRouteExpanded != null) {
            layoutRouteExpanded.post(this::updateAdaptiveMapHudLayout);
        }
        if (fullscreen) {
            hideKeyboard();
        }
        enableImmersiveMode();
    }

    private void hideKeyboard() {
        hideOneSideKeyboard();
    }

    private void setupDockButtons() {
        if (btnDashOpenMap != null) {
            btnDashOpenMap.setOnClickListener(v -> {
                if (isShowingAppGrid) showAppGridPage(false);
                setRouteExpanded(true);
            });
        }
        if (btnMapFullscreen != null) {
            btnMapFullscreen.setOnClickListener(v -> setFullscreen(!isFullscreen));
        }
        btnCarPlayHome.setOnClickListener(v -> {
            if (isShowingWallpaperPicker) {
                showWallpaperPickerPage(false, false);
            } else {
                showAppGridPage(!isShowingAppGrid);
            }
        });
        btnCarPlayHome.setOnLongClickListener(v -> {
            openDockCustomizeDialog();
            return true;
        });
        if (dockPanel != null) {
            dockPanel.setOnLongClickListener(v -> {
                openDockCustomizeDialog();
                return true;
            });
        }
    }

    private void setupSplitResizeHandles() {
        SplitLayoutHelper.attachDockWidthDragHandle(dockResizeHandle, dockPanel, (widthDp, committed) -> {
            dockWidthDp = widthDp;
            applyDockSizing(committed);
            if (committed) {
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putInt(DockCustomizer.KEY_DOCK_WIDTH_DP, dockWidthDp)
                        .putBoolean("dock_width_user_customized", true)
                        .apply();
                updateYouTubeGridColumnsDeferred();
            }
        });
        SplitLayoutHelper.attachDualSplitDragHandle(
                spacerCards, layoutDashboard, new SplitLayoutHelper.DualSplitCallback() {
                    @Override
                    public View getLeftPane() {
                        if (dualAppMode) {
                            return dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT ? cardMap : cardMedia;
                        }
                        return isRouteExpanded ? cardMap : cardMedia;
                    }

                    @Override
                    public View getRightPane() {
                        if (dualAppMode) {
                            return dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT ? cardMedia : cardMap;
                        }
                        return rightWidgetsColumn;
                    }

                    @Override
                    public boolean isDualAppMode() {
                        return dualAppMode;
                    }

                    @Override
                    public void onPreviewChanged(float ratio, int edgeAction, boolean isDualMode) {
                        if (txtDualSplitBadge == null) return;
                        txtDualSplitBadge.setVisibility(View.VISIBLE);
                        if (isDualMode) {
                            txtDualSplitBadge.setText(SplitLayoutHelper.formatSplitRatioLabel(ratio, edgeAction));
                        } else {
                            int leftPct = Math.round(ratio * 100f);
                            txtDualSplitBadge.setText(leftPct + "% | " + (100 - leftPct) + "%");
                        }
                        int stroke = (edgeAction != SplitLayoutHelper.EDGE_ACTION_STAY_SPLIT)
                                ? 0xFF30D158 : 0xFF0A84FF;
                        txtDualSplitBadge.setBackgroundDrawable(
                                CockpitThemeEngine.makeRoundedRect(MainActivity.this, 0xE6111318, stroke, 16));
                    }

                    @Override
                    public void onRatioLiveLayout(float ratio, boolean isDualMode) {
                        if (isDualMode || isRouteExpanded) {
                            updateAdaptiveMapHudLayout();
                        }
                    }

                    @Override
                    public void onRatioCommitted(float finalRatio, int edgeAction, boolean isDualMode) {
                        if (txtDualSplitBadge != null) {
                            txtDualSplitBadge.setVisibility(View.GONE);
                        }
                        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                        if (isDualMode) {
                            if (edgeAction == SplitLayoutHelper.EDGE_ACTION_COLLAPSE_LEFT) {
                                boolean rightIsMap = (dualAppOrder == SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT);
                                exitDualAppMode(rightIsMap, false, true);
                                return;
                            }
                            if (edgeAction == SplitLayoutHelper.EDGE_ACTION_COLLAPSE_RIGHT) {
                                boolean leftIsMap = (dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT);
                                exitDualAppMode(leftIsMap, false, true);
                                return;
                            }
                            splitDualLeftRatio = finalRatio;
                            SplitLayoutHelper.saveRatio(prefs, SplitLayoutHelper.KEY_DUAL_SPLIT_RATIO, finalRatio);
                            syncDashboardDualLayout(false);
                            updateAdaptiveMapHudLayout();
                            updateYouTubeGridColumnsDeferred();
                        } else {
                            splitLeftRatio = finalRatio;
                            SplitLayoutHelper.saveRatio(prefs, SplitLayoutHelper.KEY_SPLIT_LEFT_RATIO, finalRatio);
                            updateAdaptiveRightColumnMetrics();
                            updateYouTubeGridColumnsDeferred();
                            if (isRouteExpanded) {
                                updateAdaptiveMapHudLayout();
                            }
                        }
                    }
                });
        SplitLayoutHelper.PaneSwapCallback paneSwapCallback = new SplitLayoutHelper.PaneSwapCallback() {
            @Override
            public void onQuickTapSwap(View sourcePane) {
                if (dualAppMode) {
                    swapDualAppSides(true);
                } else {
                    int nextOrder = (sourcePane == cardMap)
                            ? SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT
                            : SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT;
                    enterDualAppMode(nextOrder, true);
                }
            }

            @Override
            public void onSwapDragStarted(View sourcePane) {
                updateDualDropOverlayUi(true, 0f, false, sourcePane);
            }

            @Override
            public void onSwapDragProgress(View sourcePane, float dxPx, int paneWidthPx, boolean crossedThreshold) {
                updateDualDropOverlayUi(true, dxPx, crossedThreshold, sourcePane);
            }

            @Override
            public void onSwapDragFinished(View sourcePane, boolean committedSwap, float dxPx) {
                updateDualDropOverlayUi(false, 0f, false, sourcePane);
                if (!committedSwap) return;
                if (dualAppMode) {
                    boolean sourceOnLeft = (dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT && sourcePane == cardMap)
                            || (dualAppOrder == SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT && sourcePane == cardMedia);
                    if ((sourceOnLeft && dxPx > 0f) || (!sourceOnLeft && dxPx < 0f)) {
                        swapDualAppSides(true);
                    }
                } else {
                    int order;
                    if (sourcePane == cardMap) {
                        order = dxPx >= 0f
                                ? SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT
                                : SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT;
                    } else {
                        order = dxPx >= 0f
                                ? SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT
                                : SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT;
                    }
                    enterDualAppMode(order, true);
                }
            }
        };
        SplitLayoutHelper.attachPaneSwapDragHandle(btnMapPaneDragGrip, cardMap, layoutDashboard, paneSwapCallback);
        SplitLayoutHelper.attachPaneSwapDragHandle(btnMediaPaneDragGrip, cardMedia, layoutDashboard, paneSwapCallback);
        SplitLayoutHelper.attachWeightDragHandle(
                spacerRightCards, rightWidgetsColumn, telemetryCard, cardNowPlaying, false,
                SplitLayoutHelper.MIN_RIGHT_TOP_RATIO,
                SplitLayoutHelper.MAX_RIGHT_TOP_RATIO,
                SplitLayoutHelper.DEFAULT_RIGHT_TOP_RATIO,
                (ratio, committed) -> {
                    splitRightTopRatio = ratio;
                    if (committed) {
                        SplitLayoutHelper.saveRatio(
                                getSharedPreferences(PREFS_NAME, MODE_PRIVATE),
                                SplitLayoutHelper.KEY_SPLIT_RIGHT_TOP_RATIO, ratio);
                    }
                });
    }

    private void rebuildDockItems() {
        if (dockItemsContainer == null) return;
        dockItemsContainer.removeAllViews();
        dockItemViews.clear();
        for (int i = 0; i < customDockKeys.size(); i++) {
            final String key = customDockKeys.get(i);
            ImageView iv = new ImageView(this);
            iv.setContentDescription(DockCustomizer.resolveLabel(this, key));
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setClickable(true);
            iv.setFocusable(true);
            iv.setOnClickListener(v -> executeDockKey(key));
            iv.setOnLongClickListener(v -> {
                handleDockIconLongPress(key);
                return true;
            });
            dockItemsContainer.addView(iv);
            dockItemViews.add(iv);
        }
        lastAppliedDockDrawableDp = -1;
        applyDockSizing(true);
        if (dockPanel != null) {
            dockPanel.post(() -> {
                if (!isFinishing()) applyDockSizing(true);
            });
        }
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void executeDockKey(String key) {
        if (key == null) return;
        if (DockCustomizer.KEY_MAP.equals(key)) {
            boolean wasOverlay = isShowingAppGrid
                    || isShowingWallpaperPicker
                    || (layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE);
            if (layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE) {
                hideRemoteSheet();
            }
            if (isShowingWallpaperPicker) {
                hideWallpaperPickerLayoutOnly();
                isShowingAppGrid = false;
                if (layoutAppGrid != null) layoutAppGrid.setVisibility(View.GONE);
                if (layoutDashboard != null) layoutDashboard.setVisibility(View.VISIBLE);
            }
            if (isShowingAppGrid) showAppGridPage(false);
            if (dualAppMode) {
                if (!wasOverlay) {
                    exitDualAppMode(true, rightPanelVisible, true);
                }
                updateDockHighlights();
                return;
            }
            setRouteExpanded(!isRouteExpanded);
        } else if (DockCustomizer.KEY_MUSIC.equals(key)) {
            boolean fromOverlay = (isRouteExpanded && !dualAppMode)
                    || isShowingAppGrid
                    || isShowingWallpaperPicker
                    || (layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE);
            if (layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE) {
                hideRemoteSheet();
            }
            if (isShowingWallpaperPicker) {
                hideWallpaperPickerLayoutOnly();
                isShowingAppGrid = false;
                if (layoutAppGrid != null) layoutAppGrid.setVisibility(View.GONE);
                if (layoutDashboard != null) layoutDashboard.setVisibility(View.VISIBLE);
            }
            if (isShowingAppGrid) {
                showAppGridPage(false);
            }
            if (isRouteExpanded && !dualAppMode) {
                setRouteExpanded(false);
                return;
            }
            if (dualAppMode && fromOverlay) {
                updateDockHighlights();
                return;
            }
            if (fromOverlay) {
                landOnMusicAfterMapCollapse();
                return;
            }
            if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE) {
                hideSearchPanelSafely();
            } else if (hasActiveTrackLoaded() || isAnyPlaying()) {
                if (layoutAudioStage != null && layoutAudioStage.getVisibility() == View.VISIBLE) {
                    toggleSearchResultsPanel();
                } else {
                    landOnMusicAfterMapCollapse();
                }
            } else {
                returnToYouTubeHub(YT_NAV_HOME);
            }
        } else if (DockCustomizer.KEY_CALENDAR.equals(key)) {
            showAppleCalendarDialog();
        } else if (DockCustomizer.KEY_REMOTE.equals(key)) {
            showRemoteSheet();
        } else if (DockCustomizer.KEY_WIFI.equals(key)) {
            openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi");
        } else if (DockCustomizer.KEY_BLUETOOTH.equals(key)) {
            showBluetoothManagerDialog();
        } else if (DockCustomizer.KEY_LOCAL.equals(key)) {
            if (isRouteExpanded && !dualAppMode && !playingLocalPlaylist) {
                setRouteExpanded(false);
                return;
            }
            openLocalMediaBrowser();
        } else if (DockCustomizer.KEY_SPEED.equals(key)) {
            showSpeedBubbleDialog();
        } else if (DockCustomizer.KEY_WALLPAPER.equals(key)) {
            showWallpaperPickerPage(true, false);
        } else if (DockCustomizer.KEY_SETTINGS.equals(key)) {
            openCarSettingsModal(SettingsModalHelper.TAB_WIDGETS);
        } else if (DockCustomizer.KEY_HOME.equals(key)) {
            openOriginalCarHomeScreen();
        } else if (key.startsWith(DockCustomizer.PKG_PREFIX)) {
            String pkg = key.substring(DockCustomizer.PKG_PREFIX.length());
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                try {
                    startActivity(launch);
                } catch (Exception e) {
                    Toast.makeText(this, "Không mở được ứng dụng", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "Ứng dụng chưa được cài trên xe", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void handleDockIconLongPress(final String key) {
        if (DockCustomizer.KEY_MUSIC.equals(key)) {
            showDarkChoiceDialog("Tùy chọn biểu tượng Nhạc",
                    new String[]{"Mở SmartTube / Phát thay thế", "Tùy chỉnh thanh bên trái (Thêm / Bớt app)"},
                    -1, idx -> {
                        if (idx == 0) launchSmartTubeIfInstalled();
                        else openDockCustomizeDialog();
                    });
        } else if (DockCustomizer.KEY_WIFI.equals(key)) {
            showDarkChoiceDialog("Tùy chọn Wi-Fi & Thanh trái",
                    new String[]{"Mở quản lý Bluetooth loa xe", "Tùy chỉnh thanh bên trái (Thêm / Bớt app)"},
                    -1, idx -> {
                        if (idx == 0) showBluetoothManagerDialog();
                        else openDockCustomizeDialog();
                    });
        } else {
            openDockCustomizeDialog();
        }
    }

    private void openDockCustomizeDialog() {
        DockCustomizer.showCustomizeDialog(this, customDockKeys, dockWidthDp, rightPanelVisible,
                new DockCustomizer.HostCallback() {
            @Override
            public void onDockItemsUpdated(List<String> newKeys) {
                customDockKeys.clear();
                customDockKeys.addAll(newKeys);
                DockCustomizer.saveDockKeys(getSharedPreferences(PREFS_NAME, MODE_PRIVATE), customDockKeys);
                rebuildDockItems();
            }

            @Override
            public void onDockWidthUpdated(int newWidthDp, boolean commitPrefs) {
                dockWidthDp = DockCustomizer.clampDockWidthDp(newWidthDp);
                applyDockSizing(commitPrefs);
                if (commitPrefs) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                            .edit()
                            .putInt(DockCustomizer.KEY_DOCK_WIDTH_DP, dockWidthDp)
                            .apply();
                }
            }

            @Override
            public void onRightPanelToggled(boolean visible) {
                setRightTabsVisible(visible, visible, true);
            }

            @Override
            public List<DockCustomizer.DockOption> collectInstalledAppOptions() {
                List<DockCustomizer.DockOption> out = new ArrayList<>();
                for (CarPlayTile tile : gridTiles) {
                    if (tile.packageName != null && !tile.packageName.isEmpty()) {
                        out.add(new DockCustomizer.DockOption(
                                DockCustomizer.PKG_PREFIX + tile.packageName,
                                tile.label, 0, tile.resolveInfo));
                    }
                }
                return out;
            }
        });
    }

    /** Sizes dock width, clock text, and all custom dock icons smoothly across screen sizes & item counts. */
    private void applyDockSizing(boolean refreshDrawables) {
        if (dockPanel == null) return;
        float density = getResources().getDisplayMetrics().density;
        int availH = dockPanel.getHeight() > 0 ? dockPanel.getHeight() : getResources().getDisplayMetrics().heightPixels;
        SplitLayoutHelper.DockMetrics m = SplitLayoutHelper.computeDockMetrics(
                dockWidthDp, availH, density, Math.max(1, customDockKeys.size()));

        if (dockPanel.getLayoutParams() != null) {
            dockPanel.getLayoutParams().width = m.dockWidthPx;
            dockPanel.requestLayout();
        }
        if (txtClock != null) {
            txtClock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, m.clockSp);
        }
        boolean drawIcons = refreshDrawables && Math.abs(m.iconDrawableDp - lastAppliedDockDrawableDp) >= 2;
        if (drawIcons) {
            lastAppliedDockDrawableDp = m.iconDrawableDp;
        }
        for (int i = 0; i < dockItemViews.size() && i < customDockKeys.size(); i++) {
            ImageView iv = dockItemViews.get(i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m.iconBoxPx, m.iconBoxPx);
            if (i > 0) lp.topMargin = m.iconGapPx;
            iv.setLayoutParams(lp);
            iv.setPadding(m.iconPadPx, m.iconPadPx, m.iconPadPx, m.iconPadPx);
            if (drawIcons || iv.getDrawable() == null) {
                iv.setImageDrawable(DockCustomizer.resolveDockIcon(this, customDockKeys.get(i), Math.max(28, m.iconDrawableDp)));
            }
        }
        if (btnCarPlayHome != null && btnCarPlayHome.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) btnCarPlayHome.getLayoutParams();
            lp.width = m.homeBoxPx;
            lp.height = m.homeBoxPx;
            btnCarPlayHome.setPadding(m.homePadPx, m.homePadPx, m.homePadPx, m.homePadPx);
            btnCarPlayHome.setLayoutParams(lp);
        }
    }

    private void refreshCalendarIcons() {
        for (int i = 0; i < dockItemViews.size() && i < customDockKeys.size(); i++) {
            if (DockCustomizer.KEY_CALENDAR.equals(customDockKeys.get(i))) {
                int iconDp = lastAppliedDockDrawableDp > 0 ? lastAppliedDockDrawableDp : DOCK_ICON_SIZE_DP;
                dockItemViews.get(i).setImageDrawable(
                        CarPlayIcons.createDockGlassIcon(this, CarPlayIcons.ICON_CALENDAR, iconDp));
            }
        }
        for (int i = 0; i < gridTiles.size(); i++) {
            CarPlayTile t = gridTiles.get(i);
            if (t.iconType == CarPlayIcons.ICON_CALENDAR) {
                t.cachedIcon = null;
            }
        }
        if (isShowingAppGrid && !gridTiles.isEmpty()) {
            setGridPage(currentGridPage, 0);
        }
    }

    private void showAppleCalendarDialog() {
        final java.util.Calendar todayCal = java.util.Calendar.getInstance();
        final java.util.Calendar viewCal = (java.util.Calendar) todayCal.clone();
        viewCal.set(java.util.Calendar.DAY_OF_MONTH, 1);

        int padOuter = CarPlayIcons.dp(this, 16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(padOuter, padOuter, padOuter, CarPlayIcons.dp(this, 12));
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setColor(0xFFF9F9FB);
        rootBg.setCornerRadius(CarPlayIcons.dp(this, 18));
        root.setBackground(rootBg);

        // Apple Widget Top Row: Today Summary (Left) + Month Grid (Right)
        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(split);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.setPadding(CarPlayIcons.dp(this, 4), 0, CarPlayIcons.dp(this, 14), 0);
        split.addView(leftCol, new LinearLayout.LayoutParams(
                CarPlayIcons.dp(this, 128), ViewGroup.LayoutParams.WRAP_CONTENT));

        int dowToday = todayCal.get(java.util.Calendar.DAY_OF_WEEK);
        String wdToday;
        switch (dowToday) {
            case java.util.Calendar.MONDAY: wdToday = "THỨ HAI"; break;
            case java.util.Calendar.TUESDAY: wdToday = "THỨ BA"; break;
            case java.util.Calendar.WEDNESDAY: wdToday = "THỨ TƯ"; break;
            case java.util.Calendar.THURSDAY: wdToday = "THỨ NĂM"; break;
            case java.util.Calendar.FRIDAY: wdToday = "THỨ SÁU"; break;
            case java.util.Calendar.SATURDAY: wdToday = "THỨ BẢY"; break;
            default: wdToday = "CHỦ NHẬT"; break;
        }
        TextView tvWd = new TextView(this);
        tvWd.setText(wdToday);
        tvWd.setTextColor(0xFFFF3B30);
        tvWd.setTextSize(12f);
        tvWd.setTypeface(null, android.graphics.Typeface.BOLD);
        leftCol.addView(tvWd);

        TextView tvDayBig = new TextView(this);
        tvDayBig.setText(String.valueOf(todayCal.get(java.util.Calendar.DAY_OF_MONTH)));
        tvDayBig.setTextColor(0xFF1C1C1E);
        tvDayBig.setTextSize(42f);
        tvDayBig.setIncludeFontPadding(false);
        tvDayBig.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.BOLD));
        leftCol.addView(tvDayBig);

        TextView tvSub = new TextView(this);
        tvSub.setText(String.format(Locale.US, "Thg %d, %d",
                todayCal.get(java.util.Calendar.MONTH) + 1,
                todayCal.get(java.util.Calendar.YEAR)));
        tvSub.setTextColor(0xFF8E8E93);
        tvSub.setTextSize(12f);
        leftCol.addView(tvSub);

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        split.addView(rightCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView tvMonthHeader = new TextView(this);
        tvMonthHeader.setTextColor(0xFFFF3B30);
        tvMonthHeader.setTextSize(12.5f);
        tvMonthHeader.setTypeface(null, android.graphics.Typeface.BOLD);
        tvMonthHeader.setPadding(CarPlayIcons.dp(this, 4), 0, 0, CarPlayIcons.dp(this, 6));
        rightCol.addView(tvMonthHeader);

        // Weekday column titles T2..CN
        LinearLayout wkHeader = new LinearLayout(this);
        wkHeader.setOrientation(LinearLayout.HORIZONTAL);
        String[] cols = new String[]{"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
        for (int c = 0; c < 7; c++) {
            TextView wtv = new TextView(this);
            wtv.setText(cols[c]);
            wtv.setGravity(Gravity.CENTER);
            wtv.setTextSize(10.5f);
            wtv.setTypeface(null, android.graphics.Typeface.BOLD);
            wtv.setTextColor(c >= 5 ? 0xFFAEAEB2 : 0xFF1C1C1E);
            wkHeader.addView(wtv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        rightCol.addView(wkHeader);

        final LinearLayout gridRows = new LinearLayout(this);
        gridRows.setOrientation(LinearLayout.VERTICAL);
        rightCol.addView(gridRows);

        final Runnable renderMonth = () -> {
            int y = viewCal.get(java.util.Calendar.YEAR);
            int m = viewCal.get(java.util.Calendar.MONTH);
            tvMonthHeader.setText(String.format(Locale.US, "THÁNG %d, %d", m + 1, y));
            gridRows.removeAllViews();

            java.util.Calendar probe = (java.util.Calendar) viewCal.clone();
            probe.set(java.util.Calendar.DAY_OF_MONTH, 1);
            int firstDow = probe.get(java.util.Calendar.DAY_OF_WEEK);
            int leadOffset = (firstDow == java.util.Calendar.SUNDAY) ? 6 : (firstDow - java.util.Calendar.MONDAY);
            int maxDays = probe.getActualMaximum(java.util.Calendar.DAY_OF_MONTH);
            int rows = (int) Math.ceil((leadOffset + maxDays) / 7.0);
            int cellPx = CarPlayIcons.dp(MainActivity.this, 26);

            int tY = todayCal.get(java.util.Calendar.YEAR);
            int tM = todayCal.get(java.util.Calendar.MONTH);
            int tD = todayCal.get(java.util.Calendar.DAY_OF_MONTH);

            int dayNum = 1;
            for (int r = 0; r < rows; r++) {
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER);
                row.setPadding(0, CarPlayIcons.dp(MainActivity.this, 2), 0, CarPlayIcons.dp(MainActivity.this, 2));
                for (int c = 0; c < 7; c++) {
                    int slot = r * 7 + c;
                    TextView tv = new TextView(MainActivity.this);
                    tv.setGravity(Gravity.CENTER);
                    tv.setTextSize(11.5f);
                    tv.setTypeface(null, android.graphics.Typeface.BOLD);
                    if (slot < leadOffset || dayNum > maxDays) {
                        tv.setText("");
                    } else {
                        final int d = dayNum++;
                        tv.setText(String.valueOf(d));
                        boolean isToday = (y == tY && m == tM && d == tD);
                        if (isToday) {
                            GradientDrawable circle = new GradientDrawable();
                            circle.setShape(GradientDrawable.OVAL);
                            circle.setColor(0xFFFF3B30);
                            tv.setBackground(circle);
                            tv.setTextColor(0xFFFFFFFF);
                        } else {
                            tv.setTextColor(c >= 5 ? 0xFF8E8E93 : 0xFF1C1C1E);
                        }
                    }
                    LinearLayout wrap = new LinearLayout(MainActivity.this);
                    wrap.setGravity(Gravity.CENTER);
                    wrap.addView(tv, new LinearLayout.LayoutParams(cellPx, cellPx));
                    row.addView(wrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                gridRows.addView(row);
            }
        };
        renderMonth.run();

        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        navRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        navRow.setPadding(0, CarPlayIcons.dp(this, 10), 0, 0);
        root.addView(navRow);

        Button btnPrevM = new Button(this);
        btnPrevM.setText("‹ Tháng trước");
        btnPrevM.setAllCaps(false);
        btnPrevM.setTextSize(11.5f);
        btnPrevM.setTextColor(0xFF007AFF);
        btnPrevM.setBackground(null);
        btnPrevM.setOnClickListener(v -> {
            viewCal.add(java.util.Calendar.MONTH, -1);
            renderMonth.run();
        });
        navRow.addView(btnPrevM);

        Button btnTodayM = new Button(this);
        btnTodayM.setText("Hôm nay");
        btnTodayM.setAllCaps(false);
        btnTodayM.setTextSize(11.5f);
        btnTodayM.setTypeface(null, android.graphics.Typeface.BOLD);
        btnTodayM.setTextColor(0xFFFF3B30);
        btnTodayM.setBackground(null);
        btnTodayM.setOnClickListener(v -> {
            viewCal.setTimeInMillis(todayCal.getTimeInMillis());
            viewCal.set(java.util.Calendar.DAY_OF_MONTH, 1);
            renderMonth.run();
        });
        navRow.addView(btnTodayM);

        Button btnNextM = new Button(this);
        btnNextM.setText("Tháng sau ›");
        btnNextM.setAllCaps(false);
        btnNextM.setTextSize(11.5f);
        btnNextM.setTextColor(0xFF007AFF);
        btnNextM.setBackground(null);
        btnNextM.setOnClickListener(v -> {
            viewCal.add(java.util.Calendar.MONTH, 1);
            renderMonth.run();
        });
        navRow.addView(btnNextM);

        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dlg.setContentView(root);
        dlg.setCancelable(true);
        Button btnCloseCal = new Button(this);
        btnCloseCal.setText("Đóng");
        btnCloseCal.setAllCaps(false);
        btnCloseCal.setTextSize(11.5f);
        btnCloseCal.setTypeface(null, android.graphics.Typeface.BOLD);
        btnCloseCal.setTextColor(0xFFFFFFFF);
        GradientDrawable blueBtn = new GradientDrawable();
        blueBtn.setColor(0xFF007AFF);
        blueBtn.setCornerRadius(CarPlayIcons.dp(this, 12));
        btnCloseCal.setBackground(blueBtn);
        btnCloseCal.setMinimumHeight(0);
        btnCloseCal.setMinHeight(0);
        btnCloseCal.setPadding(CarPlayIcons.dp(this, 12), CarPlayIcons.dp(this, 5),
                CarPlayIcons.dp(this, 12), CarPlayIcons.dp(this, 5));
        btnCloseCal.setOnClickListener(v -> dlg.dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = CarPlayIcons.dp(this, 8);
        navRow.addView(btnCloseCal, closeLp);

        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dlg.getWindow().setLayout(CarPlayIcons.dp(this, 430), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void launchSmartTubeIfInstalled() {
        Intent intent = getPackageManager().getLaunchIntentForPackage("com.teamsmart.videomanager.tv");
        if (intent == null) {
            intent = getPackageManager().getLaunchIntentForPackage("com.liskovsoft.smarttubetv.beta");
        }
        if (intent != null) {
            try {
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, "Không mở được SmartTube", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, "Chưa cài SmartTube", Toast.LENGTH_SHORT).show();
        }
    }

    private RemoteServer.Listener createRemoteRpcListener() {
        return new RemoteServer.Listener() {
            @Override
            public RemoteServer.StatusSnapshot getStatus() {
                return latestSnapshot;
            }

            @Override
            public List<YouTubeResolver.SearchItem> searchYouTube(String query, boolean newestFirst) throws Exception {
                final List<YouTubeResolver.SearchItem> list = ytResolver.searchBlocking(query, false);
                mainHandler.post(() -> {
                    recordSearchQuery(query);
                    currentResults.clear();
                    currentResults.addAll(list);
                    updateShowResultsButtonState();
                    activeSearchPanelTab = HISTORY_TAB_RESULTS;
                    refreshSearchPanelList();
                });
                return list;
            }

            @Override
            public void playFromRemote(String inputOrVideoId, String title) {
                mainHandler.post(() -> {
                    if (isShowingAppGrid) showAppGridPage(false);
                    layoutSearchResults.setVisibility(View.GONE);
                    int idx = -1;
                    String author = "YouTube Remote";
                    for (int i = 0; i < currentResults.size(); i++) {
                        if (currentResults.get(i).videoId.equals(inputOrVideoId)) {
                            idx = i;
                            author = currentResults.get(i).author;
                            break;
                        }
                    }
                    preferRelatedRadioNext = (idx < 0);
                    resolveAndPlay(inputOrVideoId, title != null && !title.isEmpty() ? title : null, author, idx);
                });
            }

            @Override
            public void performAction(String action) {
                mainHandler.post(() -> handleRemoteAction(action));
            }

            @Override
            public void seekFromRemote(final long positionMs) {
                mainHandler.post(() -> {
                    seekActivePlaybackToMs(positionMs);
                    showSeekBadge("⏩ " + formatDurationMs(positionMs));
                });
            }

            @Override
            public String getYouTubeHistoryJson() {
                return cachedYtHistoryJson;
            }

            @Override
            public String getLocalMediaJson() {
                try {
                    if (localMediaItems.isEmpty() && hasLocalMediaPermission() && !localMediaScanning) {
                        mainHandler.post(() -> loadLocalMediaAsync(false));
                    }
                    JSONArray arr = new JSONArray();
                    List<LocalMediaRepository.LocalMediaItem> copy = new ArrayList<>(localMediaItems);
                    for (LocalMediaRepository.LocalMediaItem m : copy) {
                        if (m == null) continue;
                        JSONObject o = new JSONObject();
                        o.put("uri", m.uriString != null ? m.uriString : "");
                        o.put("title", m.title != null ? m.title : "");
                        o.put("subtitle", m.subtitle != null ? m.subtitle : "");
                        o.put("duration", m.durationText != null ? m.durationText : "");
                        o.put("isVideo", m.isVideo);
                        arr.put(o);
                    }
                    JSONObject res = new JSONObject();
                    res.put("ok", true);
                    res.put("items", arr);
                    return res.toString();
                } catch (Exception e) {
                    return "{\"ok\":false,\"items\":[]}";
                }
            }

            @Override
            public void playLocalMediaFromRemote(final String uriOrTitle) {
                mainHandler.post(() -> {
                    if (uriOrTitle == null || uriOrTitle.isEmpty()) return;
                    if (isShowingAppGrid) showAppGridPage(false);
                    for (int i = 0; i < localMediaItems.size(); i++) {
                        LocalMediaRepository.LocalMediaItem lm = localMediaItems.get(i);
                        if (lm != null && (uriOrTitle.equals(lm.uriString) || uriOrTitle.equals(lm.title))) {
                            playLocalMediaItem(i, localMediaItems);
                            return;
                        }
                    }
                });
            }

            @Override
            public String searchPlacesJson(String query) throws Exception {
                if (routeResolver == null) {
                    throw new Exception("Bộ định tuyến đang khởi tạo, vui lòng thử lại");
                }
                List<RouteResolver.PlaceResult> list = routeResolver.searchPlacesBlocking(
                        query, lastCarLat, lastCarLon, hasLastGpsFix);
                JSONArray arr = new JSONArray();
                boolean carLocated = hasLastGpsFix && RouteResolver.isValidCoordinate(lastCarLat, lastCarLon);
                for (RouteResolver.PlaceResult p : list) {
                    JSONObject o = placeToJson(p);
                    if (carLocated) {
                        o.put("dist", RouteResolver.formatDistance(
                                RouteResolver.distanceMeters(lastCarLat, lastCarLon, p.lat, p.lon)));
                    }
                    arr.put(o);
                }
                JSONObject res = new JSONObject();
                res.put("ok", true);
                res.put("places", arr);
                return res.toString();
            }

            @Override
            public String getRoutePresetsJson() {
                return buildRoutePresetsJson();
            }

            @Override
            public String saveRoutePresetJson(
                    String slot, String name, String subtitle, double lat, double lon) throws Exception {
                if (!"home".equals(slot) && !"work".equals(slot)) {
                    throw new Exception("Loại địa điểm không hợp lệ");
                }
                String key = "home".equals(slot) ? KEY_SAVED_HOME_PLACE : KEY_SAVED_WORK_PLACE;
                if (name == null || name.trim().isEmpty() || Double.isNaN(lat) || Double.isNaN(lon)) {
                    savePresetPlace(key, null);
                } else {
                    final RouteResolver.PlaceResult saved = new RouteResolver.PlaceResult(
                            name.trim(), subtitle != null ? subtitle.trim() : "", lat, lon);
                    savePresetPlace(key, saved);
                    final String label = "home".equals(slot) ? "Nhà riêng" : "Nơi làm việc";
                    mainHandler.post(() -> Toast.makeText(
                            MainActivity.this, "Đã lưu " + label + ": " + saved.name, Toast.LENGTH_SHORT).show());
                }
                return buildRoutePresetsJson();
            }

            @Override
            public String startRouteJson(
                    String originQuery,
                    String viaQuery,
                    double destLat,
                    double destLon,
                    String destName,
                    String destQuery) throws Exception {
                if (routeResolver == null) {
                    throw new Exception("Bộ định tuyến đang khởi tạo, vui lòng thử lại");
                }
                RouteSearch search = new RouteSearch(false, false);
                search.start(() -> resolveRouteQueryBlocking(
                        originQuery, viaQuery, destLat, destLon, destName, destQuery));
                return buildRouteResponseJson(search.await(), 0);
            }

            @Override
            public String selectRouteJson(int index) throws Exception {
                List<RouteResolver.RouteData> routes = candidateRoutes;
                if (routes == null || routes.isEmpty()) {
                    throw new Exception("Chưa có tuyến đường nào để đổi");
                }
                int idx = Math.max(0, Math.min(routes.size() - 1, index));
                selectedRouteIndex = idx;
                mainHandler.post(() -> {
                    List<RouteResolver.RouteData> now = candidateRoutes; // có thể vừa thêm lựa chọn
                    if (idx < now.size()) applyRoutesOnMainThread(now, idx);
                });
                return buildRouteResponseJson(routes, idx);
            }

            @Override
            public void onServerReady(int port) {
                mainHandler.post(MainActivity.this::updateRemoteConnectionDisplays);
                // Dịch vụ dò tìm của Android bắt luồng gọi nó đứng chờ kết nối xong, nên không gọi trên luồng giao diện.
                CarThreads.start("nsd", CarThreads.CAN_WAIT, () -> registerCarPlayNsdService(port));
            }
        };
    }

    private android.net.nsd.NsdManager carNsdManager;
    private android.net.nsd.NsdManager.RegistrationListener carNsdListener;

    private final Object nsdLock = new Object();

    /** Để iPhone tìm thấy xe. Chỉ gọi trên luồng nền. */
    private void registerCarPlayNsdService(int port) {
        if (port <= 0) return;
        synchronized (nsdLock) {
            unregisterCarPlayNsdLocked();
            if (isFinishing()) return;
            try {
                android.net.nsd.NsdManager mgr = (android.net.nsd.NsdManager)
                        getApplicationContext().getSystemService(Context.NSD_SERVICE);
                if (mgr == null) return;
                android.net.nsd.NsdServiceInfo info = new android.net.nsd.NsdServiceInfo();
                info.setServiceName("CarPlay Xe");
                info.setServiceType("_carplay._tcp.");
                info.setPort(port);
                android.net.nsd.NsdManager.RegistrationListener listener =
                        new android.net.nsd.NsdManager.RegistrationListener() {
                            @Override
                            public void onServiceRegistered(android.net.nsd.NsdServiceInfo s) {
                            }

                            @Override
                            public void onRegistrationFailed(android.net.nsd.NsdServiceInfo s, int err) {
                            }

                            @Override
                            public void onServiceUnregistered(android.net.nsd.NsdServiceInfo s) {
                            }

                            @Override
                            public void onUnregistrationFailed(android.net.nsd.NsdServiceInfo s, int err) {
                            }
                        };
                mgr.registerService(info, android.net.nsd.NsdManager.PROTOCOL_DNS_SD, listener);
                carNsdManager = mgr;
                carNsdListener = listener;
            } catch (Throwable ignored) {
            }
        }
    }

    private void unregisterCarPlayNsdService() {
        synchronized (nsdLock) {
            unregisterCarPlayNsdLocked();
        }
    }

    private void unregisterCarPlayNsdLocked() {
        try {
            if (carNsdManager != null && carNsdListener != null) {
                carNsdManager.unregisterService(carNsdListener);
            }
        } catch (Throwable ignored) {
        }
        carNsdListener = null;
    }

    private void startRemoteServer() {
        RemoteServer.Listener rpcListener = createRemoteRpcListener();
        remoteServer = new RemoteServer(rpcListener);
        remoteServer.start();
        updateRemoteConnectionDisplays();
        mainHandler.postDelayed(this::refreshRemoteSnapshot, 500L);
    }

    private boolean networkReceiverRegistered = false;
    private final BroadcastReceiver networkStatusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            mainHandler.post(MainActivity.this::updateSignalAndRemoteStatus);
            if (intent != null && WifiManager.RSSI_CHANGED_ACTION.equals(intent.getAction())) {
                return; // chỉ đổi vạch sóng (vài giây một lần khi xe chạy), không cần dò lại mạng
            }
            onNetworkChanged();
            NetHealthChecker.onConnectivityBroadcast(MainActivity.this, () -> mainHandler.post(() -> {
                if (!isFinishing() && bigRouteView != null) bigRouteView.invalidate();
            }));
        }
    };

    private boolean lastTransportConnected = true;
    private final Runnable networkBackTask = () -> {
        if (isFinishing() || !NetHealthChecker.isTransportConnected(this)) return;
        ytReconnect.runNow();
        searchReconnect.runNow();
        if (ytHomeFeedFailed && !ytHomeLoading) loadYouTubeHomeFeed(false);
    };

    /** Vừa có mạng trở lại: bỏ các kết nối cũ đã chết rồi nối lại ngay, không chờ tới lượt thử kế tiếp. */
    private void onNetworkChanged() {
        boolean connected = NetHealthChecker.isTransportConnected(this);
        boolean justReturned = connected && !lastTransportConnected;
        lastTransportConnected = connected;
        if (!justReturned) return;
        CarThreads.start("drop-dead-connections", CarThreads.WAITED_FOR, TlsHelper::onNetworkChanged);
        if (ytResolver != null) ytResolver.onNetworkChanged();
        mainHandler.removeCallbacks(networkBackTask);
        mainHandler.postDelayed(networkBackTask, 1200L); // chờ DNS của điểm phát sẵn sàng
    }

    private void registerNetworkStatusMonitor() {
        if (networkReceiverRegistered) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.RSSI_CHANGED_ACTION);
        try {
            registerReceiver(networkStatusReceiver, filter);
            networkReceiverRegistered = true;
        } catch (Throwable ignored) {
        }
    }

    private void unregisterNetworkStatusMonitor() {
        if (!networkReceiverRegistered) return;
        networkReceiverRegistered = false;
        try {
            unregisterReceiver(networkStatusReceiver);
        } catch (Throwable ignored) {
        }
    }

    private boolean usbReceiverRegistered = false;
    private volatile boolean usbRescanInFlight = false;
    private boolean startupFinished = false;
    private final Runnable usbBootRetryTask = () -> refreshUsbStorageAndMediaAsync(false);

    private final BroadcastReceiver usbMediaMountReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String act = intent.getAction();
            boolean mounted = Intent.ACTION_MEDIA_MOUNTED.equals(act)
                    || Intent.ACTION_MEDIA_SCANNER_FINISHED.equals(act);
            mainHandler.removeCallbacks(usbBootRetryTask);
            mainHandler.postDelayed(() -> refreshUsbStorageAndMediaAsync(mounted), mounted ? 600L : 300L);
        }
    };

    private final BroadcastReceiver usbHardwareAttachReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            mainHandler.removeCallbacks(usbBootRetryTask);
            // Android 4.2 vold takes ~2s after USB attach to mount the partition
            mainHandler.postDelayed(() -> refreshUsbStorageAndMediaAsync(true), 2200L);
        }
    };

    private void registerUsbStorageMonitor() {
        if (usbReceiverRegistered) return;
        try {
            IntentFilter mediaFilter = new IntentFilter();
            mediaFilter.addAction(Intent.ACTION_MEDIA_MOUNTED);
            mediaFilter.addAction(Intent.ACTION_MEDIA_SCANNER_FINISHED);
            mediaFilter.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
            mediaFilter.addAction(Intent.ACTION_MEDIA_EJECT);
            mediaFilter.addAction(Intent.ACTION_MEDIA_REMOVED);
            mediaFilter.addDataScheme("file");
            registerReceiver(usbMediaMountReceiver, mediaFilter);

            IntentFilter usbHwFilter = new IntentFilter();
            usbHwFilter.addAction("android.hardware.usb.action.USB_DEVICE_ATTACHED");
            registerReceiver(usbHardwareAttachReceiver, usbHwFilter);
            usbReceiverRegistered = true;
        } catch (Throwable ignored) {
        }
    }

    private void unregisterUsbStorageMonitor() {
        mainHandler.removeCallbacks(usbBootRetryTask);
        if (!usbReceiverRegistered) return;
        usbReceiverRegistered = false;
        try {
            unregisterReceiver(usbMediaMountReceiver);
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(usbHardwareAttachReceiver);
        } catch (Throwable ignored) {
        }
    }

    private static final long STORAGE_RESCAN_INTERVAL_MS = 3L * 60_000L;
    private static final String KEY_INDEXED_MAP = "overview_indexed_map";
    private volatile String lastStorageSignature = "";
    private volatile long lastStorageScanAtMs = 0L;

    /** Vừa được cấp quyền hoặc người dùng bấm tìm lại: quét ngay dù mới quét xong. */
    private void rescanStorageNow() {
        lastStorageScanAtMs = 0L;
        refreshUsbStorageAndMediaAsync(false);
    }

    /**
     * Tìm lại bản đồ, cảnh báo và nhạc trên USB / bộ nhớ xe. Mỗi lần quét đọc nhiều thư mục nên nếu không có ổ
     * nào vừa cắm hay rút thì vài phút mới quét lại một lần, thay vì mỗi lần quay về màn hình chính.
     */
    private void refreshUsbStorageAndMediaAsync(final boolean notifyUser) {
        if (!startupFinished || usbRescanInFlight || isFinishing()) return;
        usbRescanInFlight = true;
        CarThreads.start("usb-rescan", CarThreads.CAN_WAIT, () -> {
            String signature = String.valueOf(UsbStorageHelper.collectExternalMountRoots());
            long now = android.os.SystemClock.uptimeMillis();
            if (!notifyUser && signature.equals(lastStorageSignature) && lastStorageScanAtMs > 0L
                    && now - lastStorageScanAtMs < STORAGE_RESCAN_INTERVAL_MS) {
                usbRescanInFlight = false;
                return;
            }
            lastStorageSignature = signature;
            lastStorageScanAtMs = now;

            boolean wasAvail = offlineVectorTileProvider != null && offlineVectorTileProvider.isAvailable();
            if (offlineMapStore != null) {
                offlineMapStore.resolveOrInitRootDir();
            }
            boolean nowAvail = offlineVectorTileProvider != null && offlineVectorTileProvider.reloadFromStore(offlineMapStore);
            if (trafficAlertStore != null) {
                trafficAlertStore.importLocalKmlAndGeoJsonFiles(offlineMapStore);
            }
            mainHandler.post(() -> {
                usbRescanInFlight = false;
                if (isFinishing()) return;
                if (nowAvail != wasAvail || notifyUser) {
                    CarPlayRouteView.clearSharedTileCache();
                    if (bigRouteView != null) bigRouteView.invalidate();
                    updateMapChromeButtons();
                }
                if (hasLocalMediaPermission()) {
                    loadLocalMediaAsync(false);
                }
                if ((!wasAvail && nowAvail) || notifyUser) {
                    String msg = nowAvail
                            ? "Đã nhận USB: nạp bản đồ & nhạc/video trên xe"
                            : UsbStorageHelper.describeDetectedUsbRoots();
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                }
            });
            indexPlacesFromMapOnce();
        });
    }

    /**
     * Nạp danh sách địa điểm và lấy thêm tên từ tệp bản đồ để tìm kiếm offline. Quét cả nước mất nhiều giây nên
     * chỉ làm một lần cho mỗi tệp bản đồ, ở mức ưu tiên thấp.
     */
    private void indexPlacesFromMapOnce() {
        final OfflinePlaceIndex places = offlinePlaceIndex;
        final OfflineVectorTileProvider provider = offlineVectorTileProvider;
        if (places == null) return;
        try {
            places.ensureSeededBlocking();
            String map = provider != null ? provider.getMapSignature() : "";
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            if (map.isEmpty() || map.equals(prefs.getString(KEY_INDEXED_MAP, ""))) return;
            if (!places.hasMapIndexedPlaces()) {
                provider.indexOverviewPlacesInto(places);
            }
            if (map.equals(provider.getMapSignature())) {
                prefs.edit().putString(KEY_INDEXED_MAP, map).apply();
            }
        } catch (Throwable ignored) {
            // USB bị rút giữa chừng hoặc máy hết RAM: lần sau quét lại.
        }
    }

    @SuppressWarnings("deprecation")
    private void updateSignalAndRemoteStatus() {
        if (signalStatusView == null || !statusReadQueued.compareAndSet(false, true)) return;
        try {
            statusExecutor.execute(() -> {
                statusReadQueued.set(false);
                readSignalStatus();
            });
        } catch (java.util.concurrent.RejectedExecutionException closing) {
            statusReadQueued.set(false);
        }
    }

    @SuppressWarnings("deprecation")
    private void readSignalStatus() {
        int bars = 0;
        boolean wifiConnected = false;
        boolean cellularConnected = false;
        try {
            if (connectivityManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    Network[] nets = connectivityManager.getAllNetworks();
                    if (nets != null) {
                        for (Network net : nets) {
                            NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(net);
                            if (caps == null) continue;
                            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                                NetworkInfo ni = connectivityManager.getNetworkInfo(net);
                                if (ni == null || ni.isConnected()) {
                                    wifiConnected = true;
                                }
                            } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                                NetworkInfo ni = connectivityManager.getNetworkInfo(net);
                                if (ni == null || ni.isConnected()) {
                                    cellularConnected = true;
                                }
                            }
                        }
                    }
                } else {
                    NetworkInfo wifiInfo = connectivityManager.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
                    wifiConnected = wifiInfo != null && wifiInfo.isConnected();
                    NetworkInfo cellInfo = connectivityManager.getNetworkInfo(ConnectivityManager.TYPE_MOBILE);
                    cellularConnected = cellInfo != null && cellInfo.isConnected();
                }
            }
            if (wifiManager == null || !wifiManager.isWifiEnabled()) {
                wifiConnected = false;
            }
            if (wifiConnected) {
                WifiInfo info = wifiManager.getConnectionInfo();
                if (info != null && info.getRssi() > -127 && info.getRssi() < 0) {
                    bars = Math.max(1, Math.min(4, WifiManager.calculateSignalLevel(info.getRssi(), 5)));
                } else {
                    bars = 3;
                }
            } else if (cellularConnected) {
                bars = 3;
            }
        } catch (Exception ignored) {
        }
        final int shownBars = bars;
        final boolean onWifi = wifiConnected;
        final boolean onCellular = cellularConnected;
        mainHandler.post(() -> signalStatusView.setStatus(shownBars, onWifi, onCellular, remoteServer != null));
    }

    private boolean isAnyPlaying() {
        return webEngineActive ? webIsPlaying : (player != null && player.isPlaying());
    }

    private long getActivePositionMs() {
        return webEngineActive ? webPositionMs : (player != null ? Math.max(0L, player.getCurrentPosition()) : 0L);
    }

    private long getActiveDurationMs() {
        if (webEngineActive) return webDurationMs;
        if (isPlayingLive()) return 0L; // độ dài trình phát báo chỉ là vài chục giây đang giữ sẵn
        long dur = player != null ? player.getDuration() : 0L;
        return dur > 0 ? dur : 0L;
    }

    private void updateNowPlayingUi() {
        boolean playing = isAnyPlaying();
        // Đang xin bài thì nút hiện dấu dừng: bấm vào là thôi tải, không tự phát lên nữa.
        boolean showPause = playing || isAskingYouTube();
        setTextIfChanged(txtNowPlayingTitle, currentTrackTitle);
        setTextIfChanged(txtNowPlayingSub,
                !playing && !playbackNotice.isEmpty() ? playbackNotice : currentTrackSub);
        setTextIfChanged(txtMapNowTitle, currentTrackTitle);
        if (btnDashPlayPause != null) {
            btnDashPlayPause.setImageDrawable(showPause ? iconDashPauseWhite : iconDashPlayWhite);
        }
        if (btnStagePlayPause != null) {
            btnStagePlayPause.setImageDrawable(playing || isAskingYouTube() ? iconDashPauseWhite : iconDashPlayWhite);
        }
        if (btnMapMusicPlayPause != null) {
            btnMapMusicPlayPause.setImageDrawable(showPause ? iconMapPauseDark : iconMapPlayDark);
        }
        updateUpNextBannerUi(playing);
        long pos = getActivePositionMs();
        long dur = getActiveDurationMs();
        int permille = dur > 0 ? (int) Math.min(1000L, (pos * 1000L) / dur) : 0;
        boolean live = isPlayingLive();
        String durText = live ? "Trực tiếp" : formatDurationMs(dur);
        setTextIfChanged(txtTimeDur, durText);
        setTextIfChanged(txtStageTimeDur, durText);
        String curText = live ? "" : formatDurationMs(pos);
        if (!isUserSeekingNowPlaying) {
            setTextIfChanged(txtTimeCur, curText);
            setTickingText(txtStageTimeCur, curText);
            if (progressNowPlaying != null) progressNowPlaying.setProgress(permille);
            if (progressAudioStage != null) progressAudioStage.setProgress(permille);
        }
        if (!isUserSeekingMapMusic) {
            setTickingText(txtMapMusicTime, live ? durText : curText + " / " + durText);
            if (progressMapMusicBar != null) progressMapMusicBar.setProgress(permille);
        }
        if (waveNowPlaying != null) {
            CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
            String seed = (currentTrackTitle != null ? currentTrackTitle : "")
                    + "|" + (currentTrackSub != null ? currentTrackSub : "");
            waveNowPlaying.setTrackSeed(seed);
            waveNowPlaying.setThemeColors(s.waveActive, s.waveRest, s.waveIdlePlayed, s.waveIdleRest);
            waveNowPlaying.setActiveTrack(playing || hasActiveTrackLoaded());
            waveNowPlaying.setProgressPermille(permille);
        }
        if (vinylAudioStage != null) {
            vinylAudioStage.setPlaying(playing && layoutAudioStage != null && layoutAudioStage.getVisibility() == View.VISIBLE);
        }
        if (vinylRightSolo != null) {
            boolean showRightSolo = layoutRightSoloArt != null && layoutRightSoloArt.getVisibility() == View.VISIBLE;
            vinylRightSolo.setPlaying(playing && showRightSolo);
        }
        if (layoutAudioStage != null && layoutAudioStage.getVisibility() == View.VISIBLE) {
            updateAudioStageUi();
        } else {
            refreshActiveArtwork();
        }
        if (dur > 0L) {
            updateActivePlayedTrackDurationIfMissing(dur);
        }
        updateVisibleYouTubeCardWaveformProgress(permille);
        String activeVid = activeWebVideoId != null ? activeWebVideoId : "";
        if (!activeVid.equals(lastCardHighlightVid) || playing != lastCardHighlightPlaying) {
            lastCardHighlightVid = activeVid;
            lastCardHighlightPlaying = playing;
            if (welcomeFeedAdapter != null && layoutIdleWelcome != null
                    && layoutIdleWelcome.getVisibility() == View.VISIBLE) {
                welcomeFeedAdapter.notifyDataSetChanged();
            }
            if (searchAdapter != null && layoutSearchResults != null
                    && layoutSearchResults.getVisibility() == View.VISIBLE) {
                searchAdapter.notifyDataSetChanged();
            }
        }
    }

    private void updateVisibleYouTubeCardWaveformProgress(int permille) {
        GridView activeGrid = null;
        if (layoutSearchResults != null && layoutSearchResults.getVisibility() == View.VISIBLE) {
            activeGrid = gridSearchResults;
        } else if (layoutIdleWelcome != null && layoutIdleWelcome.getVisibility() == View.VISIBLE) {
            activeGrid = gridYtHomeFeed;
        }
        if (activeGrid == null) return;
        int count = activeGrid.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = activeGrid.getChildAt(i);
            if (child == null) continue;
            OvertoneWaveformView wave = child.findViewById(R.id.waveYtCard);
            if (wave != null && wave.isActiveTrack()) {
                wave.setProgressPermille(permille);
                break;
            }
        }
    }

    private void updateDualDropOverlayUi(boolean visible, float dxPx, boolean crossedThreshold, View sourcePane) {
        if (layoutDualDropOverlay == null) return;
        if (!visible) {
            layoutDualDropOverlay.setVisibility(View.GONE);
            return;
        }
        layoutDualDropOverlay.setVisibility(View.VISIBLE);
        boolean targetRight = dxPx >= 0f;
        boolean sourceOnLeft = (sourcePane == cardMap && dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT)
                || (sourcePane == cardMedia && dualAppOrder == SplitLayoutHelper.ORDER_YT_LEFT_MAP_RIGHT)
                || !dualAppMode;
        if (txtDropZoneLeft != null) {
            boolean activeLeft = !targetRight && (!dualAppMode || !sourceOnLeft);
            txtDropZoneLeft.setText(!dualAppMode
                    ? "Thả để chia đôi\n(Đặt sang Trái)"
                    : "⇄ Đổi sang Trái");
            int fill = activeLeft && crossedThreshold ? 0x4430D158 : (activeLeft ? 0x2C0A84FF : 0x18111318);
            int stroke = activeLeft && crossedThreshold ? 0xFF30D158 : (activeLeft ? 0xFF0A84FF : 0x33FFFFFF);
            txtDropZoneLeft.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, fill, stroke, 16));
        }
        if (txtDropZoneRight != null) {
            boolean activeRight = targetRight && (!dualAppMode || sourceOnLeft);
            txtDropZoneRight.setText(!dualAppMode
                    ? "Thả để chia đôi\n(Đặt sang Phải)"
                    : "⇄ Đổi sang Phải");
            int fill = activeRight && crossedThreshold ? 0x4430D158 : (activeRight ? 0x2C0A84FF : 0x18111318);
            int stroke = activeRight && crossedThreshold ? 0xFF30D158 : (activeRight ? 0xFF0A84FF : 0x33FFFFFF);
            txtDropZoneRight.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, fill, stroke, 16));
        }
    }

    private static String formatDurationMs(long ms) {
        if (ms <= 0L) return "00:00";
        long totalSec = ms / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    private void refreshRemoteSnapshot() {
        RemoteServer.StatusSnapshot snap = new RemoteServer.StatusSnapshot();
        snap.title = txtVideoStatus != null ? txtVideoStatus.getText().toString() : "";
        snap.speedKmh = latestSpeedKmh;
        snap.isFullscreen = isFullscreen;
        snap.isPlaying = isAnyPlaying();
        snap.positionMs = getActivePositionMs();
        snap.durationMs = getActiveDurationMs();
        snap.backgroundAudio = backgroundAudioEnabled;
        snap.gpsLocked = hasLastGpsFix;
        RouteResolver.RouteData r = activeRoute;
        if (r != null) {
            snap.routeActive = true;
            snap.routeDest = r.destName;
            snap.routeIndex = selectedRouteIndex;
            snap.routeCount = candidateRoutes != null ? candidateRoutes.size() : 1;
            snap.routeSummary = RouteResolver.formatDistance(r.totalDistanceMeters)
                    + " • " + RouteResolver.formatEta(r.totalDurationSec);
            if (!r.steps.isEmpty()) {
                int idx = Math.max(0, Math.min(r.steps.size() - 1, activeStepIndex));
                RouteResolver.RouteStep st = r.steps.get(idx);
                snap.routeNextTurn = RouteResolver.maneuverArrow(st.maneuverType, st.modifier) + " " + st.instructionVi;
                snap.routeNextDist = RouteResolver.formatDistance(st.distanceMeters);
            }
        }
        if (audioManager != null) {
            try {
                int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                snap.volumePercent = max > 0 ? Math.round((cur * 100f) / max) : 50;
            } catch (Exception ignored) {
            }
        }
        latestSnapshot = snap;
        updateRemoteConnectionDisplays();
    }

    private void updateRemoteConnectionDisplays() {
        if (remoteServer == null) return;
        String url = remoteServer.getPrimaryUrl();
        setTextIfChanged(txtRemoteHint, url != null && !url.isEmpty() ? url : "Chạm để nối iPhone");
        if (layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE) {
            renderRemoteSheetContent(false);
        }
    }

    /** Bấm phát mà không có gì để phát thì phải nói ra, nếu không người lái tưởng nút bị đơ. */
    private void startOrResumePlayer() {
        if (isAskingYouTube()) { // bấm dồn lúc mạng chậm: xin lại từ đầu thì chỉ lâu thêm
            txtVideoStatus.setText("Đang tải, chờ chút: " + currentTrackTitle);
            return;
        }
        boolean stopped = player == null || player.getPlaybackState() == Player.STATE_IDLE;
        if (stopped && playingLocalPlaylist && currentLocalIndex >= 0) {
            playLocalMediaItem(currentLocalIndex, localMediaItems);
        } else if (stopped && YouTubeResolver.extractVideoId(activeWebVideoId) != null) {
            resolveAndPlay(activeWebVideoId, currentTrackTitle, currentTrackSub, currentPlayIndex);
        } else if (stopped) {
            Toast.makeText(this, "Chưa có bài nào đang mở. Chọn một bài để phát", Toast.LENGTH_SHORT).show();
        } else {
            claimSteeringWheelMediaFocus();
            if (player.getPlaybackState() == Player.STATE_ENDED) player.seekTo(0L); // nghe lại từ đầu
            player.play();
        }
    }

    /** Đặt lại đúng chữ đang hiện cũng làm Android 4.x bố trí lại cả màn hình, nên chỉ đặt khi chữ thật sự đổi. */
    private static void setTextIfChanged(TextView view, String text) {
        if (view == null) return;
        String value = text != null ? text : "";
        if (!value.contentEquals(view.getText())) view.setText(value);
    }

    /**
     * Dành cho ô có số đổi liên tục (giờ phút của bài hát, khoảng cách tới chỗ rẽ). Ô rộng "vừa đủ chữ" thì mỗi lần đổi
     * là một lần đo và xếp lại cả màn hình; giữ bề rộng cố định thì máy chỉ phải vẽ lại chữ.
     */
    private static void setTickingText(TextView view, String text) {
        if (view == null) return;
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null) {
            StringBuilder widest = new StringBuilder(text);
            for (int i = 0; i < widest.length(); i++) {
                if (Character.isDigit(widest.charAt(i))) widest.setCharAt(i, '0');
            }
            int needed = (int) Math.ceil(view.getPaint().measureText(widest, 0, widest.length()))
                    + view.getCompoundPaddingLeft() + view.getCompoundPaddingRight() + 2;
            if (params.width < needed || params.width > needed * 1.5f) {
                params.width = needed;
                view.setLayoutParams(params);
            }
        }
        if (!text.contentEquals(view.getText())) view.setText(text);
    }
    /** Kiểu hiển thị gần nhất của từng ô, để khỏi dựng lại nền và biểu tượng y hệt mỗi giây. */
    private final java.util.IdentityHashMap<View, Object> shownStyles = new java.util.IdentityHashMap<>();

    private boolean styleChanged(View view, Object style) {
        return !style.equals(shownStyles.put(view, style));
    }

    private void handleRemoteAction(String action) {
        if (action == null) return;
        switch (action) {
            case "toggle":
                if (webEngineActive) {
                    webIsPlaying = !webIsPlaying;
                    webUserPaused = !webIsPlaying;
                    if (webIsPlaying) {
                        claimSteeringWheelMediaFocus();
                        if (!trackConfirmedAdvancing) {
                            trackPlayRequestedMs = System.currentTimeMillis();
                        }
                    } else {
                        releaseAudioFocusOnly();
                    }
                    if (webFallbackMobileMode) {
                        evalWebJs("var v=document.querySelector('video');if(v){window.__carUserPaused="
                                + (webIsPlaying ? "false" : "true")
                                + ";" + (webIsPlaying ? "v.play().catch(function(){});" : "v.pause();") + "}");
                    } else {
                        evalWebJs("ytToggle();");
                    }
                } else if (isAskingYouTube()) {
                    pauseActivePlayback(); // bài cũ đang kêu hay im cũng vậy: bấm lúc đang tải là dừng
                } else if (resumePendingTrackNow()) {
                    claimSteeringWheelMediaFocus();
                } else if (player != null) {
                    int state = player.getPlaybackState();
                    boolean busy = state == Player.STATE_READY || state == Player.STATE_BUFFERING;
                    if (busy && player.getPlayWhenReady()) {
                        pauseActivePlayback();
                    } else {
                        startOrResumePlayer();
                    }
                } else {
                    startOrResumePlayer();
                }
                updateMediaSessionState();
                break;
            case "next":
                playNextTrackOrRandomRelated(true, requestSeq);
                break;
            case "prev":
                playPrevTrackFromHistory();
                break;
            case "rew":
                seekActivePlaybackBy(-15000L);
                showSeekBadge("↺ -15s");
                break;
            case "fwd":
                seekActivePlaybackBy(15000L);
                showSeekBadge("+15s ↻");
                break;
            case "fullscreen":
                setFullscreen(!isFullscreen);
                break;
            case "vol_up":
                adjustVolume(AudioManager.ADJUST_RAISE);
                break;
            case "vol_down":
                adjustVolume(AudioManager.ADJUST_LOWER);
                break;
            case "bg_audio":
                toggleBackgroundAudio();
                break;
            case "route_expand":
                setRouteExpanded(!isRouteExpanded);
                break;
            case "route_clear":
                clearActiveRoute();
                break;
        }
        updateNowPlayingUi();
        refreshRemoteSnapshot();
    }

    private void seedLastKnownLocation() {
        if (locationManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                    && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            Location loc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (loc == null) {
                loc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            }
            if (gpsStabilizer.acceptSeed(loc)) {
                lastCarLat = gpsStabilizer.lat;
                lastCarLon = gpsStabilizer.lon;
                lastCarBearing = gpsStabilizer.bearingDeg;
                if (loc != null && loc.hasBearing() && loc.getBearing() != 0f) {
                    hasCarBearing = true;
                }
                hasLastGpsFix = true;
                final double seededLat = lastCarLat;
                final double seededLon = lastCarLon;
                final long seededNow = System.currentTimeMillis();
                mainHandler.post(() -> tripTracker.seedInitialGps(
                        seededLat, seededLon, seededNow, fmtDayKey.format(new Date(seededNow))));
            }
        } catch (Exception ignored) {
        }
    }

    private void setupRouteControls() {
        if (btnBgAudio != null) {
            btnBgAudio.setOnClickListener(v -> toggleBackgroundAudio());
        }
        if (btnBtMix != null) {
            btnBtMix.setOnClickListener(v -> toggleBtParallelAudio());
        }
        if (bigRouteView != null) {
            bigRouteView.setInteractive(true);
            bigRouteView.setDisplaySettings(mapDisplaySettings);
            bigRouteView.setDarkStyle(mapDarkStyle);
            bigRouteView.setHeadingUpEnabled(mapHeadingUp);
            bigRouteView.setMode3DEnabled(map3DEnabled);
            bigRouteView.setLeftPickerOverlayVisible(routePreviewVisible);
            bigRouteView.setCameraChangedListener(this::updateMapCameraButtons);
            bigRouteView.setOnMapLongPressListener(this::handleMapLongPress);
            if (dualAppMode && activeRoute == null) {
                seedLastKnownLocation();
                bigRouteView.setRoute(null);
                bigRouteView.updateCarPosition(lastCarLat, lastCarLon, lastCarBearing, 0, hasLastGpsFix);
            }
        }
        if (layoutMapTopBanner != null) {
            layoutMapTopBanner.setOnClickListener(v -> {
                if (activeRoute == null) {
                    showCarRoutePlannerDialog();
                } else {
                    if (voiceNavigator != null && !activeRoute.steps.isEmpty()) {
                        int idx = Math.max(0, Math.min(activeRoute.steps.size() - 1, activeStepIndex));
                        RouteResolver.RouteStep cur = activeRoute.steps.get(idx);
                        RouteResolver.RouteStep nxt = (idx + 1 < activeRoute.steps.size()) ? activeRoute.steps.get(idx + 1) : null;
                        double d = RouteResolver.distanceAlongRouteToStep(
                                cur, activeRoute.polyLats, activeRoute.polyLons, 0,
                                lastCarLat, lastCarLon, lastCarLat, lastCarLon, hasLastGpsFix);
                        voiceNavigator.speakImmediate(VoiceNavigator.buildDecisiveTurnPrompt(
                                cur, nxt, Math.max(0.0, d), d >= 0.0 && d <= 50.0, activeRoute.destName));
                    } else {
                        toggleMapStepsSheet();
                    }
                }
            });
        }
        if (layoutMapSearchPill != null) {
            layoutMapSearchPill.setOnClickListener(v -> showCarRoutePlannerDialog());
        }
        if (btnMapSettings != null) {
            btnMapSettings.setOnClickListener(v -> openCarSettingsModal(SettingsModalHelper.TAB_MAP));
        }
        if (layoutHudNavCenter != null) {
            layoutHudNavCenter.setOnClickListener(v -> setRouteExpanded(true));
        }
        View btnCloseMini = findViewById(R.id.btnCloseMiniRoute);
        if (btnCloseMini != null) {
            btnCloseMini.setOnClickListener(v -> clearActiveRoute());
        }
        View btnCollapse = findViewById(R.id.btnCollapseRoute);
        if (btnCollapse != null) {
            btnCollapse.setOnClickListener(v -> setRouteExpanded(false));
        }
        if (btnCancelRouteInMap != null) {
            btnCancelRouteInMap.setOnClickListener(v -> clearActiveRoute(true));
        }
        if (btnSwitchRoute != null) {
            btnSwitchRoute.setOnClickListener(v -> showRouteSelectDialog());
        }
        if (btnMiniSwitchRoute != null) {
            btnMiniSwitchRoute.setOnClickListener(v -> showRouteSelectDialog());
        }
        View btnPickOnCar = findViewById(R.id.btnPickRouteOnCar);
        if (btnPickOnCar != null) {
            btnPickOnCar.setOnClickListener(v -> showCarRoutePlannerDialog());
        }
        if (btnFollowMode != null) {
            btnFollowMode.setOnClickListener(v -> {
                if (bigRouteView == null) return;
                boolean next = !bigRouteView.isFollowCarMode();
                bigRouteView.setFollowCarMode(next);
                updateMapChromeButtons();
            });
        }
        if (btnMapZoomIn != null) {
            btnMapZoomIn.setOnClickListener(v -> {
                if (bigRouteView != null) bigRouteView.zoomIn();
            });
        }
        if (btnMapZoomOut != null) {
            btnMapZoomOut.setOnClickListener(v -> {
                if (bigRouteView != null) bigRouteView.zoomOut();
            });
        }
        if (btnRecenterCar != null) {
            btnRecenterCar.setOnClickListener(v -> {
                if (bigRouteView == null) return;
                bigRouteView.recenterOnCar();
                updateMapChromeButtons();
                updateAdaptiveMapHudLayout();
            });
        }
        if (btnMap3D != null) {
            btnMap3D.setOnClickListener(v -> {
                map3DEnabled = !map3DEnabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_MAP_3D, map3DEnabled)
                        .apply();
                if (bigRouteView != null) bigRouteView.setMode3DEnabled(map3DEnabled);
                updateMapChromeButtons();
            });
        }
        if (btnMapCompass != null) {
            btnMapCompass.setOnClickListener(v -> {
                mapHeadingUp = !mapHeadingUp;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_MAP_HEADING_UP, mapHeadingUp)
                        .apply();
                if (bigRouteView != null) {
                    bigRouteView.setHeadingUpEnabled(mapHeadingUp);
                    if (!bigRouteView.isFollowCarMode()) {
                        bigRouteView.recenterOnCar();
                    }
                }
                updateMapChromeButtons();
                Toast.makeText(this, mapHeadingUp
                        ? "Bản đồ tự xoay theo hướng xe (Google Maps)"
                        : "Đã khóa hướng Bắc cố định", Toast.LENGTH_SHORT).show();
            });
        }
        if (btnMapTheme != null) {
            btnMapTheme.setOnClickListener(v -> {
                mapDarkStyle = !mapDarkStyle;
                mapDisplaySettings.mapType = mapDarkStyle
                        ? MapDisplaySettings.MAP_TYPE_DARK
                        : MapDisplaySettings.MAP_TYPE_STANDARD;
                applyAndSaveMapDisplaySettingsInternal();
            });
            btnMapTheme.setOnLongClickListener(v -> {
                float cur = mapDisplaySettings.dayMapBrightness;
                float next = cur > 0.72f ? 0.60f : (cur > 0.52f ? 0.45f : 0.85f);
                mapDisplaySettings.dayMapBrightness = next;
                if (mapDisplaySettings.isDarkRendering()) {
                    mapDisplaySettings.mapType = MapDisplaySettings.MAP_TYPE_STANDARD;
                }
                applyAndSaveMapDisplaySettingsInternal();
                Toast.makeText(this,
                        "Độ sáng bản đồ Sáng: " + Math.round(next * 100f) + "%",
                        Toast.LENGTH_SHORT).show();
                return true;
            });
        }
        if (btnMapLayerPopover != null) {
            btnMapLayerPopover.setOnClickListener(v -> {
                if (layoutMapTypePopover == null) return;
                boolean show = layoutMapTypePopover.getVisibility() != View.VISIBLE;
                layoutMapTypePopover.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show && layoutMapStepsSheet != null) {
                    layoutMapStepsSheet.setVisibility(View.GONE);
                }
                updateMapChromeButtons();
            });
        }
        bindMapTypePopButton(btnPopMapStandard, MapDisplaySettings.MAP_TYPE_STANDARD);
        bindMapTypePopButton(btnPopMapDark, MapDisplaySettings.MAP_TYPE_DARK);
        bindMapTypePopButton(btnPopMapSatellite, MapDisplaySettings.MAP_TYPE_SATELLITE);
        bindMapTypePopButton(btnPopMapTraffic, MapDisplaySettings.MAP_TYPE_TRAFFIC);
        bindDayBrightnessPopButton(btnPopMapDayDeep, 0.45f);
        bindDayBrightnessPopButton(btnPopMapDaySoft, 0.60f);
        bindDayBrightnessPopButton(btnPopMapDayBright, 0.85f);
        if (btnMapStepsToggle != null) {
            btnMapStepsToggle.setOnClickListener(v -> toggleMapStepsSheet());
        }
        if (btnMapMute != null) {
            btnMapMute.setOnClickListener(v -> {
                voiceNavEnabled = !voiceNavEnabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_VOICE_NAV, voiceNavEnabled)
                        .apply();
                updateMapChromeButtons();
                if (voiceNavEnabled) {
                    lastSpokenStepIndex = -1;
                    lastSpokenCloseTurn = false;
                    if (voiceNavigator != null) {
                        String prompt = "Đã bật chỉ dẫn.";
                        RouteResolver.RouteData rt = activeRoute;
                        if (rt != null && !rt.steps.isEmpty()) {
                            int idx = VoiceNavigator.findNextActionableStepIndex(rt.steps, activeStepIndex);
                            if (idx >= 0) {
                                RouteResolver.RouteStep nxt = rt.steps.get(idx);
                                double dist = RouteResolver.distanceAlongRouteToStep(
                                        nxt, rt.polyLats, rt.polyLons, 0,
                                        lastCarLat, lastCarLon, lastCarLat, lastCarLon, hasLastGpsFix);
                                RouteResolver.RouteStep fol = (idx + 1 < rt.steps.size()) ? rt.steps.get(idx + 1) : null;
                                prompt = VoiceNavigator.buildDecisiveTurnPrompt(
                                        nxt, fol, dist, dist <= 50.0, rt.destName);
                                lastSpokenStepIndex = idx;
                                lastSpokenCloseTurn = (dist <= 50.0);
                            }
                        }
                        lastSpokenVoiceAtMs = android.os.SystemClock.uptimeMillis();
                        voiceNavigator.speakImmediate(prompt);
                    }
                    Toast.makeText(this, "Đã bật giọng đọc chỉ đường", Toast.LENGTH_SHORT).show();
                } else if (voiceNavigator != null) {
                    voiceNavigator.stop();
                    Toast.makeText(this, "Đã tắt giọng đọc chỉ đường", Toast.LENGTH_SHORT).show();
                }
            });
        }
        if (btnSimulateRoute != null) {
            btnSimulateRoute.setOnClickListener(v -> toggleRouteSimulation());
        }
        if (bigRouteView != null) {
            bigRouteView.setOnCandidateRouteTapListener(this::selectPreviewRouteCandidate);
        }
        if (btnPickerBack != null) {
            btnPickerBack.setOnClickListener(v -> {
                showRoutePreviewPanel(false);
                updateMapChromeButtons();
            });
        }
        if (btnPickerEditDest != null) {
            btnPickerEditDest.setOnClickListener(v -> showCarRoutePlannerDialog());
        }
        if (btnPickerSteps != null) {
            btnPickerSteps.setOnClickListener(v -> toggleMapStepsSheet());
        }
        if (btnPickerGoogleMaps != null) {
            btnPickerGoogleMaps.setOnClickListener(v -> {
                RouteResolver.RouteData rt = getSelectedOrActiveRoute();
                if (rt != null) {
                    openGoogleMapsExternal(rt.destLat, rt.destLon, rt.destName);
                } else {
                    Toast.makeText(this, "Chưa có điểm đến để mở Google Maps", Toast.LENGTH_SHORT).show();
                }
            });
        }
        if (btnPickerStartNav != null) {
            btnPickerStartNav.setOnClickListener(v -> startNavigationFromPreview());
        }
        if (layoutRouteExpanded != null) {
            layoutRouteExpanded.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
                int w = right - left;
                int h = bottom - top;
                if (w > 0 && h > 0 && (w != lastAdaptMapW || h != lastAdaptMapH)) {
                    lastAdaptMapW = w;
                    lastAdaptMapH = h;
                    layoutRouteExpanded.post(this::updateAdaptiveMapHudLayout);
                }
            });
        }
        updateMapChromeButtons();
    }

    private boolean mapRestyleQueued = false;
    private boolean mapButtonsShort = false;
    private final Runnable mapRestyleTask = () -> {
        mapRestyleQueued = false;
        if (!isGone()) restyleMapChrome();
    };

    /**
     * Tô lại các nút và khung trên bản đồ. Việc tô chạm tới vài chục ô nên rất nặng với đầu xe, mà một cú bấm có thể gọi
     * tới đây bốn năm lần. Vì vậy chỉ ghi nhận, rồi tô đúng một lần ngay khi xử lý xong cú bấm, trước khung hình kế tiếp.
     */
    private void updateMapChromeButtons() {
        if (mapRestyleQueued) return;
        mapRestyleQueued = true;
        mainHandler.postAtFrontOfQueue(mapRestyleTask);
    }

    /** Góc nhìn vừa đổi: chỉ hai nút "Theo xe" và "Về giữa" phụ thuộc vào đó. Lúc chụm hai ngón, hàm này chạy liên tục. */
    private void updateMapCameraButtons() {
        if (bigRouteView == null) return;
        boolean follow = bigRouteView.isFollowCarMode();
        if (btnRecenterCar != null) {
            btnRecenterCar.setVisibility(!follow && !routePreviewVisible ? View.VISIBLE : View.GONE);
        }
        if (btnFollowMode == null) return;
        btnFollowMode.setVisibility(activeRoute != null ? View.VISIBLE : View.GONE);
        setTextIfChanged(btnFollowMode, mapButtonsShort
                ? (follow ? "Tuyến" : "Theo") : (follow ? "Toàn tuyến" : "Theo xe"));
        if (styleChanged(btnFollowMode, follow)) {
            int tint = follow ? 0xFF7DD3FC : 0xFF4ADE80;
            btnFollowMode.setTextColor(tint);
            btnFollowMode.setCompoundDrawablePadding(CarPlayIcons.dp(this, 3));
            btnFollowMode.setCompoundDrawablesWithIntrinsicBounds(
                    GoogleMapIcons.createInlineDrawable(this, GoogleMapIcons.ICON_OVERVIEW_FORK, 12, tint),
                    null, null, null);
        }
    }

    private void restyleMapChrome() {
        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        boolean dark = mapDarkStyle;
        boolean lightHud = s.isLight && !dark;

        int hudFill = CockpitThemeEngine.resolveMapHudBg(s, dark);
        int hudStroke = lightHud ? s.panelStroke : (s.panelStroke != 0 ? s.panelStroke : 0x40FFFFFF);
        int primaryText = lightHud ? 0xFF0F172A : 0xFFFFFFFF;
        int secondaryText = lightHud ? 0xFF475569 : (s.isLight ? 0xFFE2E8F0 : s.textSecondary);
        int chipBg = lightHud ? 0xFFF1F5F9 : s.subCardBg;
        int chipPressed = lightHud ? 0xFFE2E8F0 : s.subCardPressed;
        int chipStroke = lightHud ? 0x200F172A : s.subCardStroke;
        int dividerColor = lightHud ? 0x1E0F172A : 0x2EFFFFFF;
        int accentPrimary = s.accent;
        int accentInk = s.accentInk;
        int accentGreen = lightHud ? 0xFF059669 : 0xFF4ADE80;
        int accentRed = lightHud ? 0xFFDC2626 : 0xFFFF6B6B;

        if (layoutRouteExpanded != null) {
            layoutRouteExpanded.setBackgroundColor(dark
                    ? 0xFF141826
                    : MapDisplaySettings.blendDayBaseBackground(mapDisplaySettings.dayMapBrightness));
        }
        View topRightCapsule = findViewById(R.id.layoutMapTopRightCapsule);
        View[] mapCards = {
                layoutMapTypePopover, layoutMapStepsSheet, layoutMapRoutePickerPanel
        };
        for (View card : mapCards) {
            if (card != null) {
                card.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, hudFill, hudStroke, 15));
            }
        }
        if (layoutMapSearchPill != null) {
            layoutMapSearchPill.setBackgroundResource(R.drawable.bg_map_search_pill);
        }
        if (topRightCapsule != null) {
            topRightCapsule.setBackgroundResource(R.drawable.bg_map_search_pill);
        }
        if (layoutMapBottomCard != null) {
            layoutMapBottomCard.setBackgroundResource(R.drawable.bg_map_player_glass);
        }
        int gCardBg = 0xCC11141B;
        int gCardPress = 0xEB222836;
        int gCardStroke = 0x28FFFFFF;
        int gIconInk = 0xFFF8FAFC;
        int gActiveInk = 0xFF38BDF8;
        if (layoutMapZoomCapsule != null) {
            layoutMapZoomCapsule.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, gCardBg, gCardStroke, 19));
        }
        if (layoutMapSearchResults != null) {
            int sugFill = s.isLight ? 0xFFF8FAFC : 0xFF0E121B;
            int sugStroke = s.isLight ? 0x440F172A : 0x55FFFFFF;
            layoutMapSearchResults.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, sugFill, sugStroke, 16));
        }
        if (listMapSearchResults != null) {
            listMapSearchResults.setDivider(new android.graphics.drawable.ColorDrawable(s.hairlineColor));
            listMapSearchResults.setDividerHeight(1);
        }
        int[] divIds = {R.id.divMapTop1, R.id.divMapTop2, R.id.divMapTop3};
        for (int divId : divIds) {
            View dv = findViewById(divId);
            if (dv != null) dv.setBackgroundColor(0x28FFFFFF);
        }
        View dvZoom = findViewById(R.id.divMapZoom1);
        if (dvZoom != null) dvZoom.setBackgroundColor(0x28FFFFFF);

        boolean hasNav = activeRoute != null;
        if (layoutMapTurnCard != null) {
            layoutMapTurnCard.setVisibility((hasNav && !routePreviewVisible) ? View.VISIBLE : View.GONE);
        }
        if (layoutMapSearchPill != null) {
            layoutMapSearchPill.setVisibility(routePreviewVisible ? View.GONE : View.VISIBLE);
        }
        if (imgMapSearchPin != null) {
            imgMapSearchPin.setImageDrawable(createMapHudGlyph(MAP_HUD_PIN, 16, 0xFF60A5FA));
        }
        if (btnMapSettings != null) {
            btnMapSettings.setBackgroundResource(R.drawable.bg_map_hud_circle);
            btnMapSettings.setImageDrawable(createMapHudGlyph(MAP_HUD_GEAR, 19, 0xFFFFFFFF));
        }
        if (btnMapMute != null) {
            btnMapMute.setBackgroundResource(R.drawable.bg_map_hud_circle);
            btnMapMute.setImageDrawable(GoogleMapIcons.createInlineDrawable(
                    this,
                    voiceNavEnabled ? GoogleMapIcons.ICON_VOICE_ON : GoogleMapIcons.ICON_VOICE_MUTE,
                    19, voiceNavEnabled ? 0xFFFFFFFF : 0xFFEF4444));
        }
        if (btnMapCompass != null) {
            btnMapCompass.setBackgroundResource(R.drawable.bg_map_hud_circle);
            btnMapCompass.setImageDrawable(GoogleMapIcons.createCompassInlineDrawable(
                    this, 21, mapHeadingUp ? 35f : 0f, 0xFFFFFFFF));
        }

        if (hasNav) {
            int gMapBannerFill = dark ? 0xFF064E3B : 0xFF0B6E4F;
            int gMapThenFill = dark ? 0xFF043A2C : 0xFF08583F;
            if (layoutMapTopBanner != null) {
                layoutMapTopBanner.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, gMapBannerFill, 0x40FFFFFF, 14));
            }
            if (layoutMapThenPill != null) {
                layoutMapThenPill.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, gMapThenFill, 0x30FFFFFF, 12));
            }
        }
        if (txtMapThenText != null) txtMapThenText.setTextColor(hasNav ? 0xFFE6F4EA : primaryText);
        if (txtMapSearchHeader != null) txtMapSearchHeader.setTextColor(accentPrimary);
        View txtPopTitle = findViewById(R.id.txtMapPopoverTitle);
        if (txtPopTitle instanceof TextView) ((TextView) txtPopTitle).setTextColor(primaryText);
        View txtPopBrightTitle = findViewById(R.id.txtMapDayBrightTitle);
        if (txtPopBrightTitle instanceof TextView) ((TextView) txtPopBrightTitle).setTextColor(primaryText);
        View txtStepsTitle = findViewById(R.id.txtMapStepsTitle);
        if (txtStepsTitle instanceof TextView) ((TextView) txtStepsTitle).setTextColor(accentPrimary);
        if (listMapStepsSheet != null) {
            listMapStepsSheet.setDivider(new android.graphics.drawable.ColorDrawable(dividerColor));
            listMapStepsSheet.setDividerHeight(1);
        }

        View btnCollapse = findViewById(R.id.btnCollapseRoute);
        if (btnCollapse instanceof Button) {
            btnCollapse.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            ((Button) btnCollapse).setText("Về Nhạc");
            ((Button) btnCollapse).setTextColor(0xFFFFFFFF);
        }
        if (btnMapLayerPopover != null) {
            btnMapLayerPopover.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            String layerLabel;
            if (mapDisplaySettings.mapType == MapDisplaySettings.MAP_TYPE_SATELLITE) layerLabel = "Vệ tinh ▾";
            else if (mapDisplaySettings.mapType == MapDisplaySettings.MAP_TYPE_TRAFFIC) layerLabel = "G.Thông ▾";
            else if (mapDisplaySettings.mapType == MapDisplaySettings.MAP_TYPE_DARK) layerLabel = "Đêm ▾";
            else layerLabel = "Lớp BĐ ▾";
            btnMapLayerPopover.setText(layerLabel);
            btnMapLayerPopover.setTextColor(0xFF7DD3FC);
            btnMapLayerPopover.setCompoundDrawablePadding(CarPlayIcons.dp(this, 4));
            btnMapLayerPopover.setCompoundDrawablesWithIntrinsicBounds(
                    GoogleMapIcons.createInlineDrawable(this, GoogleMapIcons.ICON_LAYERS, 13, 0xFF7DD3FC),
                    null, null, null);
        }
        if (btnMapToggleRight != null) {
            boolean shown = rightPanelVisible && !isFullscreen;
            btnMapToggleRight.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            btnMapToggleRight.setText(getRightPanelShortLabel());
            btnMapToggleRight.setTextColor(shown ? 0xFFFFFFFF : 0xFF7DD3FC);
        }
        if (btnMapFullscreen != null) {
            btnMapFullscreen.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            btnMapFullscreen.setColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN);
        }
        if (txtMapRoadName != null) txtMapRoadName.setTextColor(0xFF93C5FD);
        if (txtMapRoadSub != null) txtMapRoadSub.setTextColor(secondaryText);

        if (txtBigTurnArrow != null) {
            int arrowTint = 0xFFFFFFFF;
            int arrowBg = hasNav ? 0x26FFFFFF : 0xFF0A84FF;
            txtBigTurnArrow.setText("");
            txtBigTurnArrow.setBackgroundDrawable(GoogleMapIcons.createCenteredButtonBg(
                    this, activeBigTurnIconId, 20, arrowTint, 0f, arrowBg, arrowBg, 8));
            shownStyles.remove(txtBigTurnArrow);
        }
        if (txtBigTurnDist != null) {
            txtBigTurnDist.setTextColor(0xFFFFFFFF);
            if (!hasNav) {
                setTickingText(txtBigTurnDist, dark ? "Bản Đồ Đêm" : "Bản Đồ");
            }
        }
        if (txtBigTurn != null) txtBigTurn.setTextColor(0xE6E6F4EA);
        if (txtBigRouteSummary != null) {
            txtBigRouteSummary.setVisibility(hasNav ? View.VISIBLE : View.GONE);
            txtBigRouteSummary.setTextColor(0xFF4ADE80);
            txtBigRouteSummary.setCompoundDrawablePadding(CarPlayIcons.dp(this, 3));
            txtBigRouteSummary.setCompoundDrawablesWithIntrinsicBounds(
                    null, null,
                    hasNav ? GoogleMapIcons.createInlineDrawable(this, GoogleMapIcons.ICON_ECO_LEAF, 11, 0xFF4ADE80) : null,
                    null);
            shownStyles.remove(txtBigRouteSummary);
        }
        if (txtBigRouteNextDist != null) {
            txtBigRouteNextDist.setTextColor(0xFFCBD5E1);
            txtBigRouteNextDist.setVisibility(hasNav ? View.VISIBLE : View.GONE);
        }

        if (btnMapZoomIn != null) {
            btnMapZoomIn.setText("");
            btnMapZoomIn.setBackgroundDrawable(GoogleMapIcons.createCenteredButtonBg(
                    this, GoogleMapIcons.ICON_ZOOM_IN, 16, gIconInk, 0f, 0x00000000, gCardPress, 16));
        }
        if (btnMapZoomOut != null) {
            btnMapZoomOut.setText("");
            btnMapZoomOut.setBackgroundDrawable(GoogleMapIcons.createCenteredButtonBg(
                    this, GoogleMapIcons.ICON_ZOOM_OUT, 16, gIconInk, 0f, 0x00000000, gCardPress, 16));
        }

        if (btnFollowMode != null) {
            btnFollowMode.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, 0x22FFFFFF, 0x38FFFFFF, 0x28FFFFFF, 12));
        }
        if (btnMap3D != null) {
            btnMap3D.setText(map3DEnabled ? "Góc nhìn 3D ✓" : "Bản đồ 2D");
            btnMap3D.setBackgroundDrawable(map3DEnabled
                    ? CockpitThemeEngine.makeRoundedRect(this, s.accent, 0, 11)
                    : CockpitThemeEngine.makeInteractiveRect(this, chipBg, chipPressed, chipStroke, 11));
            btnMap3D.setTextColor(map3DEnabled ? s.accentInk : primaryText);
        }
        if (btnMapTheme != null) {
            btnMapTheme.setText(dark ? "Chế độ Đêm ✓" : "Chế độ Sáng");
            btnMapTheme.setBackgroundDrawable(dark
                    ? CockpitThemeEngine.makeRoundedRect(this, s.accent, 0, 11)
                    : CockpitThemeEngine.makeInteractiveRect(this, chipBg, chipPressed, chipStroke, 11));
            btnMapTheme.setTextColor(dark ? s.accentInk : primaryText);
        }
        updateMapTypePopButtonsUi();
        if (btnSwitchRoute != null) {
            btnSwitchRoute.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, 0x28FFFFFF, 0x44FFFFFF, 0x32FFFFFF, 11));
            btnSwitchRoute.setTextColor(0xFF7DD3FC);
        }
        if (btnCancelRouteInMap != null) {
            btnCancelRouteInMap.setText("Thoát");
            btnCancelRouteInMap.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, 0xFFEA4335, 0xFFD93025, 0, 12));
            btnCancelRouteInMap.setTextColor(0xFFFFFFFF);
        }
        if (btnSimulateRoute != null) {
            btnSimulateRoute.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, 0x22FFFFFF, 0x38FFFFFF, 0x28FFFFFF, 12));
            btnSimulateRoute.setText(simulatingRoute ? "Dừng thử" : "Thử");
            btnSimulateRoute.setTextColor(simulatingRoute ? 0xFFFCA5A5 : 0xFF4ADE80);
        }
        if (btnRecenterCar != null) {
            btnRecenterCar.setText("Về giữa");
            btnRecenterCar.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, 0xD91E293B, 0xFF334155, 0x6638BDF8, 12));
            btnRecenterCar.setTextColor(0xFF7DD3FC);
            btnRecenterCar.setCompoundDrawablePadding(CarPlayIcons.dp(this, 4));
            btnRecenterCar.setCompoundDrawablesWithIntrinsicBounds(
                    GoogleMapIcons.createInlineDrawable(this, GoogleMapIcons.ICON_RECENTER_ARROW, 12, 0xFF7DD3FC),
                    null, null, null);
        }
        View btnPick = findViewById(R.id.btnPickRouteOnCar);
        if (btnPick instanceof Button) {
            btnPick.setVisibility(hasNav ? View.GONE : View.VISIBLE);
            btnPick.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, 0xFF0A84FF, 0xFF0066CC, 0, 12));
            ((Button) btnPick).setTextColor(0xFFFFFFFF);
        }
        if (btnMapStepsToggle != null) {
            btnMapStepsToggle.setText("");
            btnMapStepsToggle.setVisibility(hasNav ? View.VISIBLE : View.GONE);
            btnMapStepsToggle.setBackgroundDrawable(GoogleMapIcons.createCenteredButtonBg(
                    this, GoogleMapIcons.ICON_STEPS_UP, 14, 0xFFFFFFFF, 0f, 0x24FFFFFF, 0x3CFFFFFF, 10));
        }
        updateMapSpeedLimitStripUi();
        View btnCloseMap = findViewById(R.id.btnCloseMapSearch);
        if (btnCloseMap instanceof Button) {
            btnCloseMap.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, s.subCardBg, s.subCardPressed, s.subCardStroke, 12));
            ((Button) btnCloseMap).setTextColor(s.textSecondary);
        }
        // Theme route comparison & preview picker panel
        View pickerOriginBox = findViewById(R.id.layoutPickerOriginBox);
        if (pickerOriginBox != null) {
            pickerOriginBox.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, chipBg, chipStroke, 12));
        }
        View pickerOverviewBox = findViewById(R.id.layoutPickerOverviewBox);
        if (pickerOverviewBox != null) {
            pickerOverviewBox.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, chipBg, chipStroke, 12));
        }
        View pickerDistTile = findViewById(R.id.layoutPickerDistTile);
        if (pickerDistTile != null) {
            pickerDistTile.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, hudFill, chipStroke, 10));
        }
        View pickerTimeTile = findViewById(R.id.layoutPickerTimeTile);
        if (pickerTimeTile != null) {
            pickerTimeTile.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, hudFill, chipStroke, 10));
        }
        View divOrig = findViewById(R.id.divPickerOrigin);
        if (divOrig != null) divOrig.setBackgroundColor(dividerColor);
        if (btnPickerBack != null) btnPickerBack.setTextColor(primaryText);
        if (txtPickerOrigin != null) txtPickerOrigin.setTextColor(accentPrimary);
        if (txtPickerDest != null) txtPickerDest.setTextColor(primaryText);
        if (btnPickerEditDest != null) {
            btnPickerEditDest.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, hudFill, chipPressed, chipStroke, 9));
            btnPickerEditDest.setTextColor(accentPrimary);
        }
        TextView txtSection = findViewById(R.id.txtPickerSectionTitle);
        if (txtSection != null) txtSection.setTextColor(primaryText);
        if (txtPickerRouteCount != null) txtPickerRouteCount.setTextColor(accentPrimary);
        TextView txtOvTitle = findViewById(R.id.txtPickerOverviewTitle);
        if (txtOvTitle != null) txtOvTitle.setTextColor(primaryText);
        TextView txtDistLbl = findViewById(R.id.txtPickerDistLabel);
        if (txtDistLbl != null) txtDistLbl.setTextColor(secondaryText);
        TextView txtTimeLbl = findViewById(R.id.txtPickerTimeLabel);
        if (txtTimeLbl != null) txtTimeLbl.setTextColor(secondaryText);
        if (txtPickerOverviewDist != null) txtPickerOverviewDist.setTextColor(accentPrimary);
        if (txtPickerOverviewTime != null) txtPickerOverviewTime.setTextColor(accentGreen);
        if (txtPickerOverviewRoads != null) txtPickerOverviewRoads.setTextColor(secondaryText);
        if (btnPickerSteps != null) {
            btnPickerSteps.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, chipBg, chipPressed, chipStroke, 12));
            btnPickerSteps.setTextColor(primaryText);
        }
        if (btnPickerGoogleMaps != null) {
            btnPickerGoogleMaps.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, chipBg, chipPressed, chipStroke, 12));
            btnPickerGoogleMaps.setTextColor(accentPrimary);
        }
        if (btnPickerStartNav != null) {
            btnPickerStartNav.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, accentPrimary, chipPressed, 0, 12));
            btnPickerStartNav.setTextColor(accentInk);
        }
        if (btnMapPaneDragGrip != null) {
            btnMapPaneDragGrip.setBackgroundResource(R.drawable.bg_map_search_pill);
        }
        if (imgMapPaneGrip != null) {
            imgMapPaneGrip.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DRAG_GRIP, 13, 0xFFCBD5E1));
        }
        if (imgMapPaneSwap != null) {
            imgMapPaneSwap.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SWAP_PANES, 14, 0xFF7DD3FC));
        }
        if (routePreviewVisible) renderRoutePickerPanel();
        if (mapSpeedSignGauge != null) {
            mapSpeedSignGauge.setThemeSpec(s, dark);
        }
        updateAdaptiveMapHudLayout();
    }

    /** Tunes Map HUD text, button heights, and capsule visibility to fit 6-inch screens cleanly without overlap. */
    private void updateAdaptiveMapHudLayout() {
        if (layoutRouteExpanded == null) return;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float d = dm.density > 0f ? dm.density : 1f;
        int wPx = layoutRouteExpanded.getWidth();
        if (wPx <= 0 && cardMap != null) wPx = cardMap.getWidth();
        if (wPx <= 0) {
            int estDockPx = CarPlayIcons.dp(this, dockWidthDp + 28);
            int availPx = Math.max(240, dm.widthPixels - estDockPx);
            if (isFullscreen) {
                wPx = availPx;
            } else if (dualAppMode) {
                float mapFrac = (dualAppOrder == SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT)
                        ? splitDualLeftRatio : (1f - splitDualLeftRatio);
                wPx = Math.round(availPx * mapFrac);
            } else {
                wPx = !rightPanelVisible ? availPx : Math.round(availPx * splitLeftRatio);
            }
        }
        int hPx = layoutRouteExpanded.getHeight();
        if (hPx <= 0 && cardMap != null) hPx = cardMap.getHeight();
        if (hPx <= 0) hPx = dm.heightPixels;
        int mapWdp = Math.round(wPx / d);
        int mapHdp = Math.round(hPx / d);
        boolean smallPhysical = SplitLayoutHelper.isSmallPhysicalCarScreen(dm.widthPixels, dm.heightPixels, d);
        boolean compact = SplitLayoutHelper.isCompactMapViewport(mapWdp);
        boolean crampedW = mapWdp < 370;
        boolean crampedH = mapHdp < 245;
        boolean tightH = mapHdp < 370;
        boolean veryShortH = mapHdp < 310;
        boolean hideRedundantBottomMusic = dualAppMode && mapWdp < 460;

        View topBar = findViewById(R.id.layoutMapTopBar);
        if (topBar != null && topBar.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams tbLp = (ViewGroup.MarginLayoutParams) topBar.getLayoutParams();
            int tbTop = CarPlayIcons.dp(this, crampedH ? 4 : 8);
            if (tbLp.topMargin != tbTop) {
                tbLp.topMargin = tbTop;
                topBar.setLayoutParams(tbLp);
            }
        }
        int topCapsuleH = CarPlayIcons.dp(this, crampedH ? 30 : 36);
        if (layoutMapSearchPill != null && layoutMapSearchPill.getLayoutParams() != null) {
            if (layoutMapSearchPill.getLayoutParams().height != topCapsuleH) {
                layoutMapSearchPill.getLayoutParams().height = topCapsuleH;
            }
            int sPad = CarPlayIcons.dp(this, crampedW ? 8 : 11);
            layoutMapSearchPill.setPadding(sPad, 0, sPad, 0);
        }
        TextView txtSearchLbl = findViewById(R.id.txtMapSearchLabel);
        if (txtSearchLbl != null) {
            mapSearchLabelShort = crampedW;
            updateMapSearchLabel();
            txtSearchLbl.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, crampedW ? 11.5f : 12.5f);
        }
        View txtSearchChev = findViewById(R.id.txtMapSearchChevron);
        if (txtSearchChev != null) {
            txtSearchChev.setVisibility(mapWdp < 330 ? View.GONE : View.VISIBLE);
        }
        if (btnMapPaneDragGrip != null && btnMapPaneDragGrip.getLayoutParams() != null) {
            int gripH = CarPlayIcons.dp(this, crampedH ? 28 : 32);
            if (btnMapPaneDragGrip.getLayoutParams().height != gripH) {
                btnMapPaneDragGrip.getLayoutParams().height = gripH;
            }
            int gPad = CarPlayIcons.dp(this, crampedW ? 6 : 8);
            btnMapPaneDragGrip.setPadding(gPad, 0, gPad, 0);
        }
        if (imgMapPaneGrip != null) {
            imgMapPaneGrip.setVisibility(mapWdp < 320 ? View.GONE : View.VISIBLE);
        }
        View topRightCapsule = findViewById(R.id.layoutMapTopRightCapsule);
        if (topRightCapsule != null && topRightCapsule.getLayoutParams() != null
                && topRightCapsule.getLayoutParams().height != topCapsuleH) {
            topRightCapsule.getLayoutParams().height = topCapsuleH;
        }

        View btnCollapse = findViewById(R.id.btnCollapseRoute);
        if (btnCollapse instanceof Button) {
            ((Button) btnCollapse).setText((compact || mapWdp < 540) ? "Nhạc" : "Về Nhạc");
            ((Button) btnCollapse).setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    crampedW ? 10.5f : (compact ? 11f : (smallPhysical ? 12.5f : 11.5f)));
            int padH = CarPlayIcons.dp(this, crampedW ? 5 : (compact ? 7 : 9));
            btnCollapse.setPadding(padH, 0, padH, 0);
        }
        if (btnMapLayerPopover != null) {
            btnMapLayerPopover.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    crampedW ? 10.5f : (compact ? 11f : (smallPhysical ? 12.5f : 11.5f)));
            int padH = CarPlayIcons.dp(this, crampedW ? 5 : (compact ? 6 : 9));
            btnMapLayerPopover.setPadding(padH, 0, padH, 0);
            if (mapWdp < 475) {
                btnMapLayerPopover.setText("BĐ ▾");
            }
        }
        if (btnMapToggleRight != null) {
            boolean shown = (rightPanelVisible || dualAppMode) && !isFullscreen;
            btnMapToggleRight.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    crampedW ? 10.5f : (compact ? 11f : (smallPhysical ? 12.5f : 11.5f)));
            int padH = CarPlayIcons.dp(this, crampedW ? 5 : (compact ? 6 : 8));
            btnMapToggleRight.setPadding(padH, 0, padH, 0);
            if (dualAppMode && !isFullscreen) {
                btnMapToggleRight.setText(mapWdp < 350 ? "2App" : getRightPanelShortLabel());
            } else if (mapWdp < 595) {
                if (!shown) {
                    btnMapToggleRight.setText("Bật");
                } else {
                    btnMapToggleRight.setText(mapWdp < 360 ? "Ẩn" : "Ẩn phải");
                }
            } else {
                btnMapToggleRight.setText(getRightPanelShortLabel());
            }
        }
        if (layoutMapTurnCard != null) {
            layoutMapTurnCard.setVisibility((activeRoute != null && !routePreviewVisible) ? View.VISIBLE : View.GONE);
        }
        if (layoutMapSearchPill != null) {
            layoutMapSearchPill.setVisibility(routePreviewVisible ? View.GONE : View.VISIBLE);
        }
        if (layoutMapTopBanner != null) {
            layoutMapTopBanner.setMinimumWidth(CarPlayIcons.dp(this, crampedW ? 92 : (compact ? 120 : 164)));
        }
        View topLeftCluster = findViewById(R.id.layoutMapTopLeftCluster);
        if (topLeftCluster instanceof LinearLayout) {
            ((LinearLayout) topLeftCluster).setGravity(crampedH ? Gravity.CENTER_VERTICAL : Gravity.TOP);
            if (topLeftCluster.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams tlLp = (ViewGroup.MarginLayoutParams) topLeftCluster.getLayoutParams();
                int tlTop = CarPlayIcons.dp(this, crampedH ? 38 : 50);
                if (tlLp.topMargin != tlTop) {
                    tlLp.topMargin = tlTop;
                    topLeftCluster.setLayoutParams(tlLp);
                }
            }
        }
        syncMapSpeedGaugeLayout(inAppSpeedBubbleEnabled);
        if (txtBigTurnDist != null) {
            txtBigTurnDist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    compact ? 12.5f : (smallPhysical ? 14.5f : 13f));
            setTickingText(txtBigTurnDist, txtBigTurnDist.getText().toString()); // cỡ chữ đổi thì bề rộng cũng đổi
        }
        if (txtBigTurn != null) {
            txtBigTurn.setSingleLine(true);
            txtBigTurn.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txtBigTurn.setMaxWidth(CarPlayIcons.dp(this, Math.max(88, Math.min(180, mapWdp - 200))));
            txtBigTurn.setVisibility((mapWdp < 260 && activeRoute != null) ? View.GONE : View.VISIBLE);
            txtBigTurn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    compact ? 9.5f : (smallPhysical ? 11f : 10f));
        }
        if (txtMapThenText != null) {
            txtMapThenText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    smallPhysical && !compact ? 11f : 10f);
        }
        if (layoutMapThenPill != null && compact && mapWdp < 340) {
            layoutMapThenPill.setVisibility(View.GONE);
        }

        if (txtMapRoadName != null) {
            txtMapRoadName.setVisibility(mapWdp < 360 && activeRoute != null ? View.GONE : View.VISIBLE);
            txtMapRoadName.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, smallPhysical ? 10.5f : 9.5f);
        }
        if (txtBigRouteSummary != null) {
            txtBigRouteSummary.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    compact ? 10f : (smallPhysical ? 11f : 10f));
        }
        if (txtBigRouteNextDist != null) {
            txtBigRouteNextDist.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                    compact ? 9f : (smallPhysical ? 10f : 9.5f));
        }

        int botBtnH = CarPlayIcons.dp(this, (compact || crampedH) ? 28 : (smallPhysical ? 32 : 30));
        float botSp = (compact || crampedW) ? 9.5f : (smallPhysical ? 10.5f : 10f);
        int botPad = CarPlayIcons.dp(this, compact ? 8 : 10);
        if (btnRecenterCar != null) {
            btnRecenterCar.setText("Về giữa");
            btnRecenterCar.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, botSp);
            int rPad = CarPlayIcons.dp(this, compact ? 9 : 11);
            btnRecenterCar.setPadding(rPad, 0, rPad, 0);
            if (btnRecenterCar.getLayoutParams() != null) {
                btnRecenterCar.getLayoutParams().height = botBtnH;
            }
        }
        mapButtonsShort = mapWdp < 490;
        updateMapCameraButtons();
        if (btnFollowMode != null) {
            btnFollowMode.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, botSp);
            btnFollowMode.setPadding(botPad, 0, botPad, 0);
            if (btnFollowMode.getLayoutParams() != null) btnFollowMode.getLayoutParams().height = botBtnH;
        }
        if (btnCancelRouteInMap != null) {
            btnCancelRouteInMap.setText("Thoát");
            btnCancelRouteInMap.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, botSp);
            int cPad = CarPlayIcons.dp(this, compact ? 9 : 11);
            btnCancelRouteInMap.setPadding(cPad, 0, cPad, 0);
            if (btnCancelRouteInMap.getLayoutParams() != null) btnCancelRouteInMap.getLayoutParams().height = botBtnH;
        }
        if (btnSimulateRoute != null) {
            btnSimulateRoute.setText(mapWdp < 510
                    ? (simulatingRoute ? "Dừng" : "Thử")
                    : (simulatingRoute ? "Dừng thử" : "Chạy thử"));
            btnSimulateRoute.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, botSp);
            btnSimulateRoute.setPadding(botPad, 0, botPad, 0);
            if (btnSimulateRoute.getLayoutParams() != null) btnSimulateRoute.getLayoutParams().height = botBtnH;
        }
        View btnPick = findViewById(R.id.btnPickRouteOnCar);
        if (btnPick instanceof Button) {
            ((Button) btnPick).setText("Chọn đường");
            ((Button) btnPick).setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, botSp);
            int pPad = CarPlayIcons.dp(this, crampedW ? 8 : (compact ? 10 : 12));
            btnPick.setPadding(pPad, 0, pPad, 0);
            if (btnPick.getLayoutParams() != null) btnPick.getLayoutParams().height = botBtnH;
        }

        if (layoutMapBottomCard != null) {
            int padH = CarPlayIcons.dp(this, (crampedW || crampedH) ? 8 : 10);
            int padV = CarPlayIcons.dp(this, (crampedH || hideRedundantBottomMusic) ? 5 : 8);
            layoutMapBottomCard.setPadding(padH, padV, padH, padV);
        }
        if (txtMapNowTitle != null) {
            txtMapNowTitle.setVisibility(hideRedundantBottomMusic ? View.GONE : View.VISIBLE);
        }
        View seekRow = findViewById(R.id.layoutMapMusicSeekRow);
        if (seekRow != null) {
            boolean showSeek = !hideRedundantBottomMusic && (!crampedH || hasActiveTrackLoaded());
            seekRow.setVisibility(showSeek ? View.VISIBLE : View.GONE);
        }
        int musicVis = hideRedundantBottomMusic ? View.GONE : View.VISIBLE;
        if (btnMapMusicPlayPause != null) btnMapMusicPlayPause.setVisibility(musicVis);
        if (btnMapMusicPrev != null) btnMapMusicPrev.setVisibility(musicVis);
        if (btnMapMusicNext != null) btnMapMusicNext.setVisibility(musicVis);
        if (scrollMapBottomActions != null && scrollMapBottomActions.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams actLp = (ViewGroup.MarginLayoutParams) scrollMapBottomActions.getLayoutParams();
            int wantLeft = hideRedundantBottomMusic ? 0 : CarPlayIcons.dp(this, 8);
            if (actLp.leftMargin != wantLeft) {
                actLp.leftMargin = wantLeft;
                scrollMapBottomActions.setLayoutParams(actLp);
            }
        }
        int musicBtnH;
        int playW;
        int skipW;
        int skipGap;
        int musicPad;
        if (crampedW || crampedH) {
            musicBtnH = CarPlayIcons.dp(this, 32);
            playW = CarPlayIcons.dp(this, 48);
            skipW = CarPlayIcons.dp(this, 34);
            skipGap = CarPlayIcons.dp(this, 7);
            musicPad = CarPlayIcons.dp(this, 7);
        } else if (veryShortH) {
            musicBtnH = CarPlayIcons.dp(this, 36);
            playW = CarPlayIcons.dp(this, 56);
            skipW = CarPlayIcons.dp(this, 40);
            skipGap = CarPlayIcons.dp(this, 8);
            musicPad = CarPlayIcons.dp(this, 8);
        } else {
            musicBtnH = CarPlayIcons.dp(this, 40);
            playW = CarPlayIcons.dp(this, 62);
            skipW = CarPlayIcons.dp(this, 44);
            skipGap = CarPlayIcons.dp(this, 10);
            musicPad = CarPlayIcons.dp(this, 9);
        }
        if (btnMapMusicPlayPause != null && btnMapMusicPlayPause.getLayoutParams() != null) {
            ViewGroup.LayoutParams ppLp = btnMapMusicPlayPause.getLayoutParams();
            if (ppLp.width != playW || ppLp.height != musicBtnH) {
                ppLp.width = playW;
                ppLp.height = musicBtnH;
                btnMapMusicPlayPause.setLayoutParams(ppLp);
            }
            btnMapMusicPlayPause.setPadding(musicPad, musicPad, musicPad, musicPad);
        }
        if (btnMapMusicPrev != null && btnMapMusicPrev.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams prevLp = (ViewGroup.MarginLayoutParams) btnMapMusicPrev.getLayoutParams();
            if (prevLp.width != skipW || prevLp.height != musicBtnH || prevLp.leftMargin != skipGap) {
                prevLp.width = skipW;
                prevLp.height = musicBtnH;
                prevLp.leftMargin = skipGap;
                btnMapMusicPrev.setLayoutParams(prevLp);
            }
            btnMapMusicPrev.setPadding(musicPad, musicPad, musicPad, musicPad);
        }
        if (btnMapMusicNext != null && btnMapMusicNext.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams nextLp = (ViewGroup.MarginLayoutParams) btnMapMusicNext.getLayoutParams();
            if (nextLp.width != skipW || nextLp.height != musicBtnH || nextLp.leftMargin != skipGap) {
                nextLp.width = skipW;
                nextLp.height = musicBtnH;
                nextLp.leftMargin = skipGap;
                btnMapMusicNext.setLayoutParams(nextLp);
            }
            btnMapMusicNext.setPadding(musicPad, musicPad, musicPad, musicPad);
        }

        if (layoutMapLeftHudStack instanceof LinearLayout) {
            ((LinearLayout) layoutMapLeftHudStack).setOrientation(
                    crampedH ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        }
        int circlePx = CarPlayIcons.dp(this, crampedH ? 28 : (veryShortH ? 34 : 38));
        int circleGapPx = CarPlayIcons.dp(this, crampedH ? 4 : 5);
        ImageView[] leftCircles = {btnMapSettings, btnMapMute, btnMapCompass};
        for (int i = 0; i < leftCircles.length; i++) {
            ImageView iv = leftCircles[i];
            if (iv == null || !(iv.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) continue;
            ViewGroup.MarginLayoutParams cLp = (ViewGroup.MarginLayoutParams) iv.getLayoutParams();
            int topM = (!crampedH && i > 0) ? circleGapPx : 0;
            int leftM = (crampedH && i > 0) ? circleGapPx : 0;
            if (cLp.width != circlePx || cLp.height != circlePx || cLp.topMargin != topM || cLp.leftMargin != leftM) {
                cLp.width = circlePx;
                cLp.height = circlePx;
                cLp.topMargin = topM;
                cLp.leftMargin = leftM;
                iv.setLayoutParams(cLp);
            }
            int cPad = CarPlayIcons.dp(this, crampedH ? 6 : (i == 2 ? 8 : 9));
            iv.setPadding(cPad, cPad, cPad, cPad);
        }

        if (layoutMapZoomCapsule instanceof LinearLayout) {
            ((LinearLayout) layoutMapZoomCapsule).setOrientation(
                    crampedH ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            if (layoutMapZoomCapsule.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams zFlp = (FrameLayout.LayoutParams) layoutMapZoomCapsule.getLayoutParams();
                zFlp.gravity = crampedH ? (Gravity.BOTTOM | Gravity.END) : (Gravity.BOTTOM | Gravity.START);
                zFlp.width = crampedH ? ViewGroup.LayoutParams.WRAP_CONTENT : CarPlayIcons.dp(this, 38);
                layoutMapZoomCapsule.setLayoutParams(zFlp);
            }
        }
        View dvZoom = findViewById(R.id.divMapZoom1);
        if (dvZoom != null && dvZoom.getLayoutParams() != null) {
            int dw = crampedH ? CarPlayIcons.dp(this, 1) : CarPlayIcons.dp(this, 22);
            int dh = crampedH ? CarPlayIcons.dp(this, 16) : CarPlayIcons.dp(this, 1);
            if (dvZoom.getLayoutParams().width != dw || dvZoom.getLayoutParams().height != dh) {
                dvZoom.getLayoutParams().width = dw;
                dvZoom.getLayoutParams().height = dh;
                dvZoom.requestLayout();
            }
        }
        int zBtnW = crampedH ? CarPlayIcons.dp(this, 30) : ViewGroup.LayoutParams.MATCH_PARENT;
        int zBtnH = CarPlayIcons.dp(this, crampedH ? 28 : (veryShortH ? 28 : (tightH ? 32 : 34)));
        Button[] zoomBtns = {btnMapZoomIn, btnMapZoomOut};
        for (Button b : zoomBtns) {
            if (b == null || b.getLayoutParams() == null) continue;
            if (b.getLayoutParams().width != zBtnW || b.getLayoutParams().height != zBtnH) {
                b.getLayoutParams().width = zBtnW;
                b.getLayoutParams().height = zBtnH;
                b.requestLayout();
            }
        }

        if (imgMapMusicCover != null && imgMapMusicCover.getLayoutParams() != null) {
            if (crampedW || hideRedundantBottomMusic) {
                imgMapMusicCover.setVisibility(View.GONE);
            } else {
                imgMapMusicCover.setVisibility(View.VISIBLE);
                int coverPx = CarPlayIcons.dp(this, crampedH ? 48 : (veryShortH ? 54 : (tightH ? 64 : 68)));
                if (imgMapMusicCover.getLayoutParams().width != coverPx
                        || imgMapMusicCover.getLayoutParams().height != coverPx) {
                    imgMapMusicCover.getLayoutParams().width = coverPx;
                    imgMapMusicCover.getLayoutParams().height = coverPx;
                    imgMapMusicCover.requestLayout();
                }
            }
        }
        if (layoutMapRoutePickerPanel != null && layoutMapRoutePickerPanel.getLayoutParams() != null) {
            int maxPickerPx = Math.max(CarPlayIcons.dp(this, 150), hPx - CarPlayIcons.dp(this, crampedH ? 44 : 60));
            int targetPickerH = Math.min(CarPlayIcons.dp(this, 305), maxPickerPx);
            int targetPickerW = (mapWdp < 420 && wPx > 0)
                    ? Math.min(CarPlayIcons.dp(this, 266), Math.max(CarPlayIcons.dp(this, 200), wPx - CarPlayIcons.dp(this, 16)))
                    : CarPlayIcons.dp(this, 266);
            if (layoutMapRoutePickerPanel.getLayoutParams().height != targetPickerH
                    || layoutMapRoutePickerPanel.getLayoutParams().width != targetPickerW) {
                layoutMapRoutePickerPanel.getLayoutParams().height = targetPickerH;
                layoutMapRoutePickerPanel.getLayoutParams().width = targetPickerW;
                layoutMapRoutePickerPanel.requestLayout();
            }
        }
        updateZoomAndStepsBottomOffsets();
        if (layoutMapBottomCard != null) {
            layoutMapBottomCard.post(this::updateZoomAndStepsBottomOffsets);
        }
        updateMapSpeedLimitStripUi();
    }

    private void updateZoomAndStepsBottomOffsets() {
        if (layoutRouteExpanded == null) return;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float d = dm.density > 0f ? dm.density : 1f;
        int hPx = layoutRouteExpanded.getHeight();
        if (hPx <= 0) hPx = dm.heightPixels;
        int mapHdp = Math.round(hPx / d);
        boolean crampedH = mapHdp < 245;
        boolean veryShortH = mapHdp < 310;
        int fallbackCardH = CarPlayIcons.dp(this, crampedH ? 72 : (veryShortH ? 96 : 112));
        int cardH = (layoutMapBottomCard != null && layoutMapBottomCard.getVisibility() == View.VISIBLE
                && layoutMapBottomCard.getHeight() > 0)
                ? layoutMapBottomCard.getHeight()
                : fallbackCardH;
        int outerBotMargin = CarPlayIcons.dp(this, 6);
        int gap = CarPlayIcons.dp(this, crampedH ? 6 : 10);
        if (layoutMapZoomCapsule != null && layoutMapZoomCapsule.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams zLp = (ViewGroup.MarginLayoutParams) layoutMapZoomCapsule.getLayoutParams();
            int targetBot = cardH + outerBotMargin + gap;
            int sideM = CarPlayIcons.dp(this, 8);
            if (zLp.bottomMargin != targetBot || zLp.leftMargin != sideM || zLp.rightMargin != sideM) {
                zLp.bottomMargin = targetBot;
                zLp.leftMargin = sideM;
                zLp.rightMargin = sideM;
                layoutMapZoomCapsule.setLayoutParams(zLp);
            }
        }
    }

    private void bindMapTypePopButton(Button btn, final int targetMapType) {
        if (btn == null) return;
        btn.setOnClickListener(v -> {
            mapDisplaySettings.mapType = targetMapType;
            mapDarkStyle = mapDisplaySettings.isDarkRendering();
            applyAndSaveMapDisplaySettingsInternal();
            if (layoutMapTypePopover != null) {
                layoutMapTypePopover.setVisibility(View.GONE);
            }
        });
    }

    private void bindDayBrightnessPopButton(Button btn, final float brightnessLevel) {
        if (btn == null) return;
        btn.setOnClickListener(v -> {
            mapDisplaySettings.dayMapBrightness = MapDisplaySettings.clampDayBrightness(brightnessLevel);
            if (mapDisplaySettings.isDarkRendering()) {
                mapDisplaySettings.mapType = MapDisplaySettings.MAP_TYPE_STANDARD;
                mapDarkStyle = false;
            }
            applyAndSaveMapDisplaySettingsInternal();
            if (layoutMapTypePopover != null) {
                layoutMapTypePopover.setVisibility(View.GONE);
            }
        });
    }

    private void updateMapTypePopButtonsUi() {
        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        boolean lightHud = s.isLight && !mapDarkStyle;
        int chipBg = lightHud ? 0xFFF1F5F9 : s.subCardBg;
        int chipStroke = lightHud ? 0x200F172A : s.subCardStroke;
        int idleText = lightHud ? 0xFF0F172A : 0xFFFFFFFF;
        Button[] btns = {btnPopMapStandard, btnPopMapDark, btnPopMapSatellite, btnPopMapTraffic};
        String[] baseNames = {"Chuẩn", "Đêm", "Vệ tinh", "Giao thông"};
        for (int i = 0; i < btns.length; i++) {
            Button b = btns[i];
            if (b == null) continue;
            boolean active = mapDisplaySettings.mapType == i;
            b.setText(active ? (baseNames[i] + " ✓") : baseNames[i]);
            b.setBackgroundDrawable(active
                    ? CockpitThemeEngine.makeRoundedRect(this, s.accent, 0, 11)
                    : CockpitThemeEngine.makeInteractiveRect(this, chipBg, s.subCardPressed, chipStroke, 11));
            b.setTextColor(active ? s.accentInk : idleText);
        }
        Button[] bBtns = {btnPopMapDayDeep, btnPopMapDaySoft, btnPopMapDayBright};
        float[] bLevels = {0.45f, 0.60f, 0.85f};
        String[] bLabels = {"Rất dịu 45%", "Dịu xe 60%", "Sáng nhẹ 85%"};
        int closestIdx = 1;
        float bestDiff = Float.MAX_VALUE;
        for (int i = 0; i < bLevels.length; i++) {
            float diff = Math.abs(mapDisplaySettings.dayMapBrightness - bLevels[i]);
            if (diff < bestDiff) {
                bestDiff = diff;
                closestIdx = i;
            }
        }
        boolean showDayBrightActive = !mapDarkStyle && bestDiff <= 0.12f;
        for (int i = 0; i < bBtns.length; i++) {
            Button b = bBtns[i];
            if (b == null) continue;
            boolean active = showDayBrightActive && i == closestIdx;
            b.setText(active ? (bLabels[i] + " ✓") : bLabels[i]);
            b.setBackgroundDrawable(active
                    ? CockpitThemeEngine.makeRoundedRect(this, s.accent, 0, 11)
                    : CockpitThemeEngine.makeInteractiveRect(this, chipBg, s.subCardPressed, chipStroke, 11));
            b.setTextColor(active ? s.accentInk : idleText);
        }
    }

    private void applyAndSaveMapDisplaySettingsInternal() {
        mapDarkStyle = mapDisplaySettings.isDarkRendering();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        mapDisplaySettings.save(prefs);
        prefs.edit().putBoolean(KEY_MAP_DARK, mapDarkStyle).apply();
        if (bigRouteView != null) {
            bigRouteView.setDisplaySettings(mapDisplaySettings);
            bigRouteView.setDarkStyle(mapDarkStyle);
            bigRouteView.invalidate();
        }
        updateMapChromeButtons();
        syncMapSpeedGaugeLayout(inAppSpeedBubbleEnabled);
        updateRouteProgressFromCarPosition();
    }

    @Override
    public void onRoutePreferencesChanged() {
        if (routeResolver != null) routeResolver.clearLastRouteNotice();
        renderPickerFilterChips();
        updateMapChromeButtons();
        if (activeRoute != null) {
            rerouteActivePreviewForCurrentOptions();
        } else {
            candidateRoutes = Collections.emptyList();
            selectedRouteIndex = 0;
        }
    }

    private RouteResolver.RouteData getSelectedOrActiveRoute() {
        List<RouteResolver.RouteData> routes = candidateRoutes;
        if (routes != null && !routes.isEmpty()) {
            int idx = Math.max(0, Math.min(routes.size() - 1, selectedRouteIndex));
            return routes.get(idx);
        }
        return activeRoute;
    }

    private void openGoogleMapsExternal(double destLat, double destLon, String destName) {
        if (Double.isNaN(destLat) || Double.isNaN(destLon)) {
            Toast.makeText(this, "Chưa có tọa độ điểm đến để mở Google Maps", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean avoidHighways = mapDisplaySettings.routePreference == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY;
        boolean avoidTolls = mapDisplaySettings.avoidTolls;
        String navUriStr = RouteResolver.buildGoogleMapsNavigationUri(
                destLat, destLon, destName, avoidHighways, avoidTolls);
        Uri navUri = Uri.parse(navUriStr);
        Intent navIntent = new Intent(Intent.ACTION_VIEW, navUri);
        navIntent.setPackage("com.google.android.apps.maps");
        try {
            startActivity(navIntent);
            return;
        } catch (Exception ignored) {
        }
        try {
            Intent generic = new Intent(Intent.ACTION_VIEW, navUri);
            startActivity(generic);
        } catch (Exception e) {
            Toast.makeText(this, "Không mở được Google Maps hoặc ứng dụng bản đồ", Toast.LENGTH_SHORT).show();
        }
    }

    private void surfaceRouteNoticeIfPresent() {
        if (routeResolver == null) return;
        String notice = routeResolver.getLastRouteNotice();
        if (notice != null && !notice.trim().isEmpty()) {
            routeResolver.clearLastRouteNotice();
            Toast.makeText(this, notice.trim(), Toast.LENGTH_LONG).show();
        }
    }

    private void rerouteActivePreviewForCurrentOptions() {
        final RouteResolver.RouteData cur = getSelectedOrActiveRoute();
        if (cur == null || routeResolver == null) return;
        final boolean keepPreview = routePreviewVisible;
        final double oLat = (!keepPreview && hasLastGpsFix) ? lastCarLat : cur.originLat;
        final double oLon = (!keepPreview && hasLastGpsFix) ? lastCarLon : cur.originLon;
        final String oName = (!keepPreview && hasLastGpsFix)
                ? "Vị trí xe"
                : ((cur.originName != null && !cur.originName.isEmpty()) ? cur.originName : "Vị trí xe");
        final RouteResolver.RouteOptions opts = mapDisplaySettings.toRouteOptions();
        final RouteResolver.RouteQuery query = new RouteResolver.RouteQuery(
                oLat, oLon, oName,
                cur.hasVia ? cur.viaLat : Double.NaN, cur.hasVia ? cur.viaLon : Double.NaN, cur.viaName,
                cur.destLat, cur.destLon, cur.destName != null ? cur.destName : "", opts);
        routeSessionGen++;
        rerouteInProgress = false;
        if (keepPreview && txtPickerOverviewRoads != null) {
            txtPickerOverviewRoads.setText("Đang tính lại tuyến gợi ý...");
        }
        new RouteSearch(keepPreview, false).start(() -> query);
    }

    private void renderPickerFilterChips() {
        populateRouteFilterChips(layoutPickerFilterChips, false, this::onRoutePreferencesChanged);
    }

    private void populateRouteFilterChips(
            LinearLayout container, boolean forceDarkStyle, final Runnable onAfterChange) {
        if (container == null) return;
        String shown = mapDisplaySettings.routePreference + "|" + mapDisplaySettings.avoidTolls
                + "|" + cockpitThemeId + "|" + mapDarkStyle;
        if (shown.equals(container.getTag()) && container.getChildCount() > 0) return;
        container.setTag(shown);
        container.removeAllViews();

        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        boolean lightHud = !forceDarkStyle && s.isLight && !mapDarkStyle;
        int idleBg = lightHud ? 0xFFF1F5F9 : 0xFF1F2737;
        int idlePressed = lightHud ? 0xFFE2E8F0 : 0xFF2B354B;
        int idleStroke = lightHud ? 0x240F172A : 0x33FFFFFF;
        int idleText = lightHud ? 0xFF1E293B : 0xFFE2E8F0;
        int activeBg = forceDarkStyle ? 0xFF1A73E8 : s.accent;
        int activeText = forceDarkStyle ? 0xFFFFFFFF : s.accentInk;

        final String[] labels = new String[]{
                "Đa tuyến", "Tránh cao tốc", "Ngắn nhất", "Cao tốc", "Tránh thu phí"
        };
        final int[] prefs = new int[]{
                MapDisplaySettings.ROUTE_PREF_BALANCED,
                MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY,
                MapDisplaySettings.ROUTE_PREF_SHORTEST,
                MapDisplaySettings.ROUTE_PREF_EXPRESSWAY,
                -1
        };

        int hPad = CarPlayIcons.dp(this, 10);
        int hDp = CarPlayIcons.dp(this, 28);
        int gap = CarPlayIcons.dp(this, 6);
        for (int i = 0; i < labels.length; i++) {
            final int prefVal = prefs[i];
            boolean selected = (prefVal >= 0)
                    ? (mapDisplaySettings.routePreference == prefVal)
                    : mapDisplaySettings.avoidTolls;

            Button chip = new Button(this);
            chip.setAllCaps(false);
            chip.setSingleLine(true);
            chip.setText(selected ? ("✓ " + labels[i]) : labels[i]);
            chip.setTextSize(10.5f);
            chip.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            chip.setPadding(hPad, 0, hPad, 0);
            chip.setMinHeight(0);
            chip.setMinimumHeight(0);
            chip.setMinWidth(0);
            chip.setMinimumWidth(0);
            chip.setTextColor(selected ? activeText : idleText);
            chip.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this,
                    selected ? activeBg : idleBg,
                    selected ? activeBg : idlePressed,
                    selected ? 0 : idleStroke,
                    14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, hDp);
            if (i < labels.length - 1) lp.rightMargin = gap;
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                if (prefVal >= 0) {
                    if (mapDisplaySettings.routePreference == prefVal) return;
                    mapDisplaySettings.routePreference = prefVal;
                } else {
                    mapDisplaySettings.avoidTolls = !mapDisplaySettings.avoidTolls;
                }
                applyAndSaveMapDisplaySettingsInternal();
                if (onAfterChange != null) onAfterChange.run();
            });
            container.addView(chip);
        }
    }

    private void toggleMapStepsSheet() {
        if (layoutMapStepsSheet == null || activeRoute == null || activeRoute.steps == null) return;
        boolean show = layoutMapStepsSheet.getVisibility() != View.VISIBLE;
        if (show) {
            if (layoutMapTypePopover != null) layoutMapTypePopover.setVisibility(View.GONE);
            ViewGroup.LayoutParams rawLp = layoutMapStepsSheet.getLayoutParams();
            if (rawLp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) rawLp;
                mlp.leftMargin = CarPlayIcons.dp(this, routePreviewVisible ? 286 : 8);
                int cardH = (layoutMapBottomCard != null && layoutMapBottomCard.getHeight() > 0)
                        ? layoutMapBottomCard.getHeight()
                        : CarPlayIcons.dp(this, 108);
                mlp.bottomMargin = routePreviewVisible
                        ? CarPlayIcons.dp(this, 12)
                        : (cardH + CarPlayIcons.dp(this, 12));
                layoutMapStepsSheet.setLayoutParams(mlp);
            }
            fillMapStepsList();
            layoutMapStepsSheet.setVisibility(View.VISIBLE);
        } else {
            layoutMapStepsSheet.setVisibility(View.GONE);
        }
    }

    private void fillMapStepsList() {
        if (listMapStepsSheet == null || activeRoute == null) return;
        List<String> rows = new ArrayList<>();
        for (int i = Math.max(0, activeStepIndex); i < activeRoute.steps.size(); i++) {
            RouteResolver.RouteStep st = activeRoute.steps.get(i);
            String arrow = RouteResolver.maneuverArrow(st.maneuverType, st.modifier);
            String dist = st.distanceMeters > 0 ? (" (" + RouteResolver.formatDistance(st.distanceMeters) + ")") : "";
            rows.add(arrow + "  " + st.instructionVi + dist);
        }
        if (rows.isEmpty()) rows.add("Đang đi thẳng tới " + activeRoute.destName);
        ArrayAdapter<String> adp = new ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_1, rows) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(mapDarkStyle ? 0xFFF3F4F6 : 0xFF111827);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                tv.setPadding(8, 6, 8, 6);
                return tv;
            }
        };
        listMapStepsSheet.setAdapter(adp);
    }

    private static final int MAP_HUD_GEAR = 1;
    private static final int MAP_HUD_PIN = 3;

    private Drawable createMapHudGlyph(final int kind, final int sizeDp, final int tintColor) {
        final int px = CarPlayIcons.dp(this, Math.max(10, sizeDp));
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            private final RectF rect = new RectF();

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                if (b == null || b.isEmpty()) return;
                float s = Math.min(b.width(), b.height());
                float left = b.exactCenterX() - s * 0.5f;
                float top = b.exactCenterY() - s * 0.5f;
                c.save();
                c.translate(left, top);
                paint.reset();
                paint.setAntiAlias(true);
                paint.setColor(tintColor);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);

                if (kind == MAP_HUD_GEAR) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1.6f, s * 0.11f));
                    float cx = s * 0.5f;
                    float cy = s * 0.5f;
                    c.drawCircle(cx, cy, s * 0.22f, paint);
                    paint.setStrokeWidth(Math.max(2.0f, s * 0.135f));
                    for (int i = 0; i < 8; i++) {
                        double rad = i * Math.PI / 4.0;
                        float cos = (float) Math.cos(rad);
                        float sin = (float) Math.sin(rad);
                        c.drawLine(cx + s * 0.27f * cos, cy + s * 0.27f * sin,
                                cx + s * 0.39f * cos, cy + s * 0.39f * sin, paint);
                    }
                } else if (kind == MAP_HUD_PIN) {
                    paint.setStyle(Paint.Style.FILL);
                    float cx = s * 0.50f;
                    float cy = s * 0.38f;
                    float r = s * 0.26f;
                    path.reset();
                    path.moveTo(cx, s * 0.88f);
                    path.cubicTo(s * 0.32f, s * 0.65f, cx - r, cy + r * 0.45f, cx - r, cy);
                    rect.set(cx - r, cy - r, cx + r, cy + r);
                    path.arcTo(rect, 180f, 180f, false);
                    path.cubicTo(cx + r, cy + r * 0.45f, s * 0.68f, s * 0.65f, cx, s * 0.88f);
                    path.close();
                    c.drawPath(path, paint);
                    paint.setColor(0xFF141820);
                    c.drawCircle(cx, cy, r * 0.38f, paint);
                }
                c.restore();
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter colorFilter) {
                paint.setColorFilter(colorFilter);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }

            @Override
            public int getIntrinsicWidth() {
                return px;
            }

            @Override
            public int getIntrinsicHeight() {
                return px;
            }
        };
    }

    private void maybeRefreshRoadAndSpeedLimitAsync(final double lat, final double lon, boolean force) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) return;
        if (roadInfoExecutor.isShutdown()) return;
        long now = android.os.SystemClock.uptimeMillis();
        boolean jumpedFar = !Double.isNaN(lastRoadLookupLat) && !Double.isNaN(lastRoadLookupLon)
                && RouteResolver.distanceMeters(lat, lon, lastRoadLookupLat, lastRoadLookupLon) > 500.0;
        if (jumpedFar) {
            speedLimitStabilityFilter.reset();
            resetTrafficVoiceAlertState();
        }
        if (!force && !jumpedFar && roadLookupInFlight) return;
        if (!force && !jumpedFar && (now - lastRoadLookupAtMs) < 1800L) return;
        if (!force && !jumpedFar && !Double.isNaN(lastRoadLookupLat)
                && RouteResolver.distanceMeters(lat, lon, lastRoadLookupLat, lastRoadLookupLon) < 35.0
                && (now - lastRoadLookupAtMs) < 9000L) {
            return;
        }
        roadLookupInFlight = true;
        lastRoadLookupAtMs = now;
        lastRoadLookupLat = lat;
        lastRoadLookupLon = lon;
        final float queryBearingDeg = simulatingRoute
                ? simBearing
                : (hasCarBearing ? lastCarBearing : Float.NaN);
        final String hintRoad = activeRoadName != null ? activeRoadName : "";
        roadInfoExecutor.execute(() -> {
            TrafficAlertStore.SpeedLimitInfo resolvedInfo = null;
            String road = "";
            try {
                if (trafficAlertStore != null) {
                    resolvedInfo = trafficAlertStore.resolveSpeedLimitInfo(
                            lat, lon, offlineVectorTileProvider, queryBearingDeg, hintRoad, true);
                    trafficAlertStore.syncCorridorIfMovedAsync(lat, lon, 10_000);
                    if (resolvedInfo != null && !resolvedInfo.roadName.isEmpty()) {
                        road = resolvedInfo.roadName;
                    }
                }
                if (road.isEmpty() && offlineVectorTileProvider != null && offlineVectorTileProvider.isAvailable()) {
                    String[] info = offlineVectorTileProvider.queryRoadInfoAt(lat, lon);
                    if (info != null && info[0] != null) {
                        road = info[0].trim();
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                final TrafficAlertStore.SpeedLimitInfo finalInfo = resolvedInfo;
                final String finalRoad = road;
                mainHandler.post(() -> {
                    roadLookupInFlight = false;
                    if (isFinishing()) return;
                    TrafficAlertStore.SpeedLimitInfo stabilized = null;
                    if (finalInfo != null) {
                        TrafficAlertStore.SpeedLimitInfo candidate = finalInfo;
                        if (candidate.roadName.isEmpty() && !finalRoad.isEmpty()) {
                            candidate = new TrafficAlertStore.SpeedLimitInfo(
                                    candidate.limitKmh,
                                    finalRoad,
                                    candidate.source,
                                    candidate.verifiedOsm,
                                    candidate.cameraLimitKmh,
                                    candidate.nearestCameraDistM);
                        }
                        stabilized = speedLimitStabilityFilter.update(
                                candidate, lat, lon, android.os.SystemClock.uptimeMillis());
                    }
                    if (stabilized != null) {
                        activeSpeedLimitKmh = stabilized.limitKmh;
                        activeSpeedLimitVerified = stabilized.verifiedOsm;
                        activeSpeedLimitSource = stabilized.source;
                        activeCameraLimitKmh = stabilized.cameraLimitKmh;
                        activeNearestCameraDistM = stabilized.nearestCameraDistM;
                        if (!stabilized.roadName.isEmpty()) {
                            activeRoadName = stabilized.roadName;
                        } else if (!finalRoad.isEmpty()) {
                            activeRoadName = finalRoad;
                        }
                        maybeAnnounceTrafficAlerts(
                                stabilized, lat, lon, android.os.SystemClock.uptimeMillis());
                    } else if (!finalRoad.isEmpty()) {
                        activeRoadName = finalRoad;
                    }
                    int displaySpeed = getDisplaySpeedKmh();
                    if (mapSpeedSignGauge != null) {
                        mapSpeedSignGauge.setTelemetry(displaySpeed, activeSpeedLimitKmh, mapDarkStyle);
                    }
                    updateMapSpeedLimitStripUi();
                    updateCurrentRoadBannerUi();
                    maybeAlertOverspeed(displaySpeed);
                });
            }
        });
    }

    private void updateMapSpeedLimitStripUi() {
        if (txtMapSpeedLimitBadge == null) return;
        int displaySpeed = getDisplaySpeedKmh();
        boolean hasLimit = activeSpeedLimitKmh > 0;
        boolean isTt38 = !activeSpeedLimitVerified
                && activeSpeedLimitSource != null
                && activeSpeedLimitSource.startsWith("tt38_");
        int hardTol = activeSpeedLimitVerified ? 3 : 4;
        boolean overHard = hasLimit && displaySpeed > activeSpeedLimitKmh + hardTol;
        boolean overSoft = hasLimit && displaySpeed > activeSpeedLimitKmh;
        String camSuffix = (activeNearestCameraDistM >= 0 && activeNearestCameraDistM <= 500)
                ? (" • Cam " + activeNearestCameraDistM + "m")
                : "";
        if (hasLimit) {
            setTextIfChanged(txtMapSpeedLimitBadge, "Giới hạn: " + activeSpeedLimitKmh + " km/h"
                    + (isTt38 ? " (Luật TT38)" : "")
                    + camSuffix);
            if (overHard) {
                styleSpeedLimitBadge(0xFFFCA5A5, 0x55EF4444, 0x88EF4444);
            } else if (overSoft) {
                styleSpeedLimitBadge(0xFFFDE68A, 0x44F59E0B, 0x77F59E0B);
            } else {
                styleSpeedLimitBadge(0xFFE2E8F0, 0, 0);
            }
        } else {
            boolean compactNoRoute = activeRoute == null;
            String baseText = compactNoRoute
                    ? "Giới hạn: -- km/h (chưa có OSM maxspeed)"
                    : "Giới hạn: -- km/h";
            setTextIfChanged(txtMapSpeedLimitBadge, baseText + camSuffix);
            if (!camSuffix.isEmpty()) {
                styleSpeedLimitBadge(0xFFFDE68A, 0x33F59E0B, 0x66F59E0B);
            } else {
                styleSpeedLimitBadge(0xFF94A3B8, 0, 0);
            }
        }
    }

    private void styleSpeedLimitBadge(int textColor, int fill, int stroke) {
        if (!styleChanged(txtMapSpeedLimitBadge, textColor)) return;
        txtMapSpeedLimitBadge.setTextColor(textColor);
        if (fill == 0) {
            txtMapSpeedLimitBadge.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        } else {
            txtMapSpeedLimitBadge.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, fill, stroke, 7));
        }
    }
    private void maybeAlertOverspeed(int displaySpeedKmh) {
        boolean isTt38Arterial = !activeSpeedLimitVerified
                && activeSpeedLimitSource != null
                && activeSpeedLimitSource.startsWith("tt38_")
                && activeSpeedLimitKmh >= 40;
        if (activeSpeedLimitKmh <= 0 || (!activeSpeedLimitVerified && !isTt38Arterial)) {
            overspeedBelowLimitSinceMs = 0L;
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (displaySpeedKmh <= activeSpeedLimitKmh) {
            if (overspeedBelowLimitSinceMs == 0L) {
                overspeedBelowLimitSinceMs = now;
            } else if ((now - overspeedBelowLimitSinceMs) >= 3_000L) {
                lastOverspeedAlertAtMs = 0L;
                lastOverspeedAlertLimit = 0;
            }
            return;
        }
        if (overspeedBelowLimitSinceMs > 0L && (now - overspeedBelowLimitSinceMs) >= 3_000L) {
            lastOverspeedAlertAtMs = 0L;
            lastOverspeedAlertLimit = 0;
        }
        overspeedBelowLimitSinceMs = 0L;
        int allowanceKmh = activeSpeedLimitVerified ? 2 : 4;
        if (displaySpeedKmh <= activeSpeedLimitKmh + allowanceKmh) {
            return;
        }
        if (!launcherVisible || isFinishing()) {
            return;
        }
        if (!isRouteExpanded && !overspeedVoiceEnabled) {
            return;
        }
        if (lastOverspeedAlertAtMs > 0L) {
            long elapsed = now - lastOverspeedAlertAtMs;
            if (lastOverspeedAlertLimit == activeSpeedLimitKmh && elapsed < 15_000L) {
                return;
            }
            if (lastOverspeedAlertLimit != activeSpeedLimitKmh && elapsed < 5_000L) {
                return;
            }
        }
        lastOverspeedAlertAtMs = now;
        lastOverspeedAlertLimit = activeSpeedLimitKmh;
        Toast.makeText(this,
                "Bạn đã vượt quá giới hạn tốc độ (" + displaySpeedKmh + " / " + activeSpeedLimitKmh + " km/h)",
                Toast.LENGTH_SHORT).show();
        if (voiceNavEnabled && overspeedVoiceEnabled && voiceNavigator != null) {
            lastSpokenVoiceAtMs = now;
            voiceNavigator.speakAlertWithChime("Bạn đã vượt quá giới hạn tốc độ.");
        }
    }

    private void resetTrafficVoiceAlertState() {
        lastAnnouncedSpeedLimitKmh = 0;
        lastLimitVoiceAtMs = 0L;
        lastCameraVoiceAtMs = 0L;
        lastCameraAlertLat = Double.NaN;
        lastCameraAlertLon = Double.NaN;
    }

    private void maybeAnnounceTrafficAlerts(
            TrafficAlertStore.SpeedLimitInfo stabilized, double lat, double lon, long nowMs) {
        if (stabilized == null) return;
        boolean canSpeak = voiceNavEnabled
                && vietmapAlertVoiceEnabled
                && launcherVisible
                && !isFinishing()
                && voiceNavigator != null;
        boolean isTt38MajorRoad = !stabilized.verifiedOsm
                && stabilized.source != null
                && stabilized.source.startsWith("tt38_")
                && !TrafficAlertStore.SOURCE_TT38_ALLEY.equals(stabilized.source);
        if ((stabilized.verifiedOsm || isTt38MajorRoad)
                && stabilized.limitKmh >= 30
                && stabilized.limitKmh != lastAnnouncedSpeedLimitKmh) {
            if (canSpeak) {
                if (lastLimitVoiceAtMs == 0L || (nowMs - lastLimitVoiceAtMs) >= 12_000L) {
                    lastAnnouncedSpeedLimitKmh = stabilized.limitKmh;
                    lastLimitVoiceAtMs = nowMs;
                    lastSpokenVoiceAtMs = nowMs;
                    voiceNavigator.speakAlertWithChime(
                            "Tốc độ giới hạn " + stabilized.limitKmh + " ki lô mét trên giờ.");
                }
            } else if (!voiceNavEnabled || !vietmapAlertVoiceEnabled) {
                lastAnnouncedSpeedLimitKmh = stabilized.limitKmh;
            }
        }
        if (canSpeak
                && stabilized.nearestCameraDistM >= 40
                && stabilized.nearestCameraDistM <= 450) {
            boolean timeOk = (lastCameraVoiceAtMs == 0L) || ((nowMs - lastCameraVoiceAtMs) >= 60_000L);
            boolean distOk = Double.isNaN(lastCameraAlertLat)
                    || Double.isNaN(lastCameraAlertLon)
                    || RouteResolver.distanceMeters(lastCameraAlertLat, lastCameraAlertLon, lat, lon) >= 700.0;
            if (timeOk && distOk) {
                lastCameraVoiceAtMs = nowMs;
                lastCameraAlertLat = lat;
                lastCameraAlertLon = lon;
                lastSpokenVoiceAtMs = nowMs;
                voiceNavigator.speakAlertWithChime("Phía trước có camera phạt nguội.");
            }
        }
    }

    private void updateCurrentRoadBannerUi() {
        if (txtMapRoadName == null) return;
        String primary = activeRoadName;
        if ((primary == null || primary.isEmpty()) && activeRoute != null && activeRoute.steps != null
                && activeStepIndex >= 0 && activeStepIndex < activeRoute.steps.size()) {
            RouteResolver.RouteStep st = activeRoute.steps.get(activeStepIndex);
            if (st != null && st.streetName != null && !st.streetName.isEmpty()) {
                primary = st.streetName;
            }
        }
        if (primary == null || primary.isEmpty()) {
            primary = hasLastGpsFix ? "Bản đồ GPS" : "";
        }
        setTextIfChanged(txtMapRoadName, primary);
        setTextIfChanged(txtMapRoadSub, activeRoute != null && mapDisplaySettings.showDestCard
                ? "Hướng tới: " + activeRoute.destName
                : TrafficAlertStore.formatSpeedLimitSourceLabel(activeSpeedLimitSource));
    }

    private void setupSpeedBubble() {
        if (carSpeedGauge != null) {
            carSpeedGauge.setOnClickListener(v -> showSpeedBubbleDialog());
        }
        View.OnClickListener openGpsSettingsClick = v -> openCarSettingsModal(SettingsModalHelper.TAB_GPS);
        if (txtGpsStatus != null) {
            txtGpsStatus.setOnClickListener(openGpsSettingsClick);
        }
        if (dotGps != null) {
            dotGps.setOnClickListener(openGpsSettingsClick);
        }
        bindTelemetryResetAction(R.id.btnResetTripDist, "Đã đặt lại chuyến đi", () -> tripTracker.resetTripDistance());
        bindTelemetryResetAction(R.id.btnResetTodayDist, "Đã đặt lại quãng đường hôm nay", () -> tripTracker.resetTodayDistance());
        bindTelemetryResetAction(R.id.btnResetDriveTime, "Đã đặt lại thời gian lái xe", () -> tripTracker.resetDriveTime());
        bindTelemetryResetAction(R.id.btnResetAvgSpeed, "Đã đặt lại tốc độ trung bình", () -> tripTracker.resetAverageSpeed());
        if (speedBubbleView == null) return;

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        inAppSpeedBubbleEnabled = prefs.getBoolean(KEY_IN_APP_BUBBLE, true);
        boolean defaultSysBubble = SpeedBubbleService.canDrawSystemOverlay(this);
        sysSpeedBubbleEnabled = prefs.getBoolean(KEY_SYS_SPEED_BUBBLE, defaultSysBubble);

        speedBubbleView.setSpeedData(getDisplaySpeedKmh(), false);
        speedBubbleView.setVisibility(inAppSpeedBubbleEnabled ? View.VISIBLE : View.GONE);
        syncMapSpeedGaugeLayout(inAppSpeedBubbleEnabled);

        final float savedTx = prefs.getFloat(KEY_BUBBLE_TX, 0f);
        final float savedTy = prefs.getFloat(KEY_BUBBLE_TY, 0f);
        speedBubbleView.post(() -> clampBubbleTranslation(savedTx, savedTy, false));
        speedBubbleView.postDelayed(() -> clampBubbleTranslation(
                speedBubbleView.getTranslationX(), speedBubbleView.getTranslationY(), false), 350L);

        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        speedBubbleView.setOnTouchListener(new View.OnTouchListener() {
            private float startTx;
            private float startTy;
            private float downRawX;
            private float downRawY;
            private boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startTx = v.getTranslationX();
                        startTy = v.getTranslationY();
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downRawX;
                        float dy = event.getRawY() - downRawY;
                        if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                            dragging = true;
                        }
                        if (dragging) {
                            clampBubbleTranslation(startTx + dx, startTy + dy, false);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragging) {
                            clampBubbleTranslation(v.getTranslationX(), v.getTranslationY(), true);
                        } else {
                            showSpeedBubbleDialog();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });

        if (sysSpeedBubbleEnabled && SpeedBubbleService.canDrawSystemOverlay(this)) {
            SpeedBubbleService.syncOverlay(this, false, getDisplaySpeedKmh());
        }
    }

    private void clampBubbleTranslation(float targetTx, float targetTy, boolean persist) {
        if (speedBubbleView == null) return;
        View parent = (View) speedBubbleView.getParent();
        if (parent != null && parent.getWidth() > 0 && speedBubbleView.getWidth() > 0) {
            float minTx = -speedBubbleView.getLeft();
            float maxTx = Math.max(minTx, parent.getWidth() - speedBubbleView.getRight());
            float minTy = -speedBubbleView.getTop();
            float maxTy = Math.max(minTy, parent.getHeight() - speedBubbleView.getBottom());
            targetTx = Math.max(minTx, Math.min(maxTx, targetTx));
            targetTy = Math.max(minTy, Math.min(maxTy, targetTy));
        }
        speedBubbleView.setTranslationX(targetTx);
        speedBubbleView.setTranslationY(targetTy);
        if (persist) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putFloat(KEY_BUBBLE_TX, targetTx)
                    .putFloat(KEY_BUBBLE_TY, targetTy)
                    .apply();
        }
    }

    private void showSpeedBubbleDialog() {
        openCarSettingsModal(SettingsModalHelper.TAB_WIDGETS);
    }

    private void applyTelemetryVisibilityUi() {
        if (carSpeedGauge != null) {
            carSpeedGauge.setVisibility(showSpeedGaugeEnabled ? View.VISIBLE : View.GONE);
        }
        int statsVis = showTripStatsEnabled ? View.VISIBLE : View.GONE;
        if (colTripLeft != null) colTripLeft.setVisibility(statsVis);
        if (colTripRight != null) colTripRight.setVisibility(statsVis);
    }

    private void resetSplitLayoutDefaults() {
        dockWidthDp = DockCustomizer.DEFAULT_DOCK_WIDTH_DP;
        splitLeftRatio = SplitLayoutHelper.DEFAULT_LEFT_RATIO;
        splitRightTopRatio = SplitLayoutHelper.DEFAULT_RIGHT_TOP_RATIO;
        splitDualLeftRatio = SplitLayoutHelper.DEFAULT_DUAL_RATIO;
        dualAppOrder = SplitLayoutHelper.ORDER_MAP_LEFT_YT_RIGHT;
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit()
                .putInt(DockCustomizer.KEY_DOCK_WIDTH_DP, dockWidthDp)
                .putInt(SplitLayoutHelper.KEY_DUAL_APP_ORDER, dualAppOrder)
                .apply();
        SplitLayoutHelper.saveRatio(prefs, SplitLayoutHelper.KEY_SPLIT_LEFT_RATIO, splitLeftRatio);
        SplitLayoutHelper.saveRatio(prefs, SplitLayoutHelper.KEY_SPLIT_RIGHT_TOP_RATIO, splitRightTopRatio);
        SplitLayoutHelper.saveRatio(prefs, SplitLayoutHelper.KEY_DUAL_SPLIT_RATIO, splitDualLeftRatio);
        applyDockSizing(true);
        SplitLayoutHelper.applyLinearWeights(telemetryCard, cardNowPlaying, splitRightTopRatio);
        applyRightPanelVisibility(false);
        syncDashboardDualLayout(false);
        updateRightPanelToggleButtonUi();
        updateYouTubeGridColumnsDeferred();
        Toast.makeText(this, "Đã đặt lại tỷ lệ chia màn hình mặc định", Toast.LENGTH_SHORT).show();
    }

    private void openCarSettingsModal(int initialTab) {
        class ModalHostBridge implements SettingsModalHelper.HostBridge, SettingsModalHelper.RouteSettingsBridge {
            @Override
            public boolean isSpeedGaugeShown() {
                return showSpeedGaugeEnabled;
            }

            @Override
            public void setSpeedGaugeShown(boolean shown) {
                showSpeedGaugeEnabled = shown;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_SHOW_SPEED_GAUGE, shown)
                        .apply();
                applyTelemetryVisibilityUi();
            }

            @Override
            public boolean isTripStatsShown() {
                return showTripStatsEnabled;
            }

            @Override
            public void setTripStatsShown(boolean shown) {
                showTripStatsEnabled = shown;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_SHOW_TRIP_STATS, shown)
                        .apply();
                applyTelemetryVisibilityUi();
            }

            @Override
            public int getGpsSpeedOffsetKmh() {
                return gpsSpeedOffsetKmh;
            }

            @Override
            public void setGpsSpeedOffsetKmh(int offsetKmh) {
                gpsSpeedOffsetKmh = TripTelemetryTracker.clampGpsSpeedOffset(offsetKmh);
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putInt(KEY_GPS_SPEED_OFFSET, gpsSpeedOffsetKmh)
                        .apply();
                lastUiSpeedKmh = -1;
                updateSpeedUi(simulatingRoute ? simSpeedKmh : latestSpeedKmh);
            }

            @Override
            public int getRawGpsSpeedKmh() {
                return simulatingRoute ? simSpeedKmh : latestSpeedKmh;
            }

            @Override
            public int getDisplaySpeedKmh() {
                return MainActivity.this.getDisplaySpeedKmh();
            }

            @Override
            public String getGpsSignalStatusText() {
                if (lastGpsDotState == 2 && gpsStabilizer.hasFix && !gpsStabilizer.isSignalStale(6500L)) {
                    return "GPS Mạnh (±" + Math.round(gpsStabilizer.accuracyMeters) + "m)";
                }
                if (lastGpsUiText != null && !lastGpsUiText.isEmpty()) {
                    return lastGpsUiText;
                }
                return "Đang dò tín hiệu GPS...";
            }

            @Override
            public int getGpsSignalState() {
                if (lastGpsDotState == 2 && gpsStabilizer.hasFix && !gpsStabilizer.isSignalStale(6500L)) {
                    return 2;
                }
                return lastGpsDotState;
            }

            @Override
            public String getGpsFixTimeText() {
                if (gpsStabilizer.lastFixWallMs <= 0L) return "--:--:--";
                return new SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        .format(new Date(gpsStabilizer.lastFixWallMs));
            }

            @Override
            public String getGpsDetailText() {
                if (!gpsStabilizer.hasFix) {
                    return "Chưa khóa vệ tinh";
                }
                String prov = (gpsStabilizer.lastProviderName != null && !gpsStabilizer.lastProviderName.isEmpty())
                        ? gpsStabilizer.lastProviderName.toUpperCase(Locale.US)
                        : "GPS";
                return "±" + Math.round(gpsStabilizer.accuracyMeters) + " m • Nguồn " + prov;
            }

            @Override
            public boolean isGpsLagReductionEnabled() {
                return gpsLagReductionEnabled;
            }

            @Override
            public void setGpsLagReductionEnabled(boolean enabled) {
                gpsLagReductionEnabled = enabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_GPS_LAG_REDUCTION, enabled)
                        .apply();
                gpsStabilizer.setFilterOptions(gpsLagReductionEnabled, gpsDenoiseEnabled);
            }

            @Override
            public boolean isGpsDenoiseEnabled() {
                return gpsDenoiseEnabled;
            }

            @Override
            public void setGpsDenoiseEnabled(boolean enabled) {
                gpsDenoiseEnabled = enabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_GPS_DENOISE, enabled)
                        .apply();
                gpsStabilizer.setFilterOptions(gpsLagReductionEnabled, gpsDenoiseEnabled);
            }

            @Override
            public boolean isGpsTrackHistoryEnabled() {
                return gpsTrackHistoryEnabled;
            }

            @Override
            public void setGpsTrackHistoryEnabled(boolean enabled) {
                gpsTrackHistoryEnabled = enabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_GPS_TRACK_HISTORY, enabled)
                        .apply();
            }

            @Override
            public void resetTripOdometer() {
                tripTracker.resetTripDistance();
                tripTracker.resetDriveTime();
                tripTracker.resetAverageSpeed();
                tripTracker.saveToPrefs(tripPrefs());
                updateTelemetryStatsUi();
                Toast.makeText(MainActivity.this, "Đã đặt lại số đo chuyến đi", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void refreshGpsNow() {
                startGpsUpdates();
                Toast.makeText(MainActivity.this, "Đang dò lại tín hiệu GPS...", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void openLocationSystemSettings() {
                openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Vị trí GPS");
            }

            @Override
            public boolean isInAppBubbleEnabled() {
                return inAppSpeedBubbleEnabled;
            }

            @Override
            public void setInAppBubbleEnabled(boolean enabled) {
                inAppSpeedBubbleEnabled = enabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_IN_APP_BUBBLE, enabled)
                        .apply();
                syncMapSpeedGaugeLayout(enabled);
                if (speedBubbleView != null) {
                    speedBubbleView.setVisibility(View.GONE);
                }
            }

            @Override
            public boolean isSysBubbleEnabled() {
                return sysSpeedBubbleEnabled;
            }

            @Override
            public void toggleSysBubble() {
                if (sysSpeedBubbleEnabled) {
                    setSystemSpeedBubbleEnabled(false);
                    Toast.makeText(MainActivity.this, "Đã tắt bong bóng tốc độ nổi", Toast.LENGTH_SHORT).show();
                } else if (SpeedBubbleService.canDrawSystemOverlay(MainActivity.this)) {
                    setSystemSpeedBubbleEnabled(true);
                    Toast.makeText(MainActivity.this, "Đã bật bong bóng nổi trên mọi app!", Toast.LENGTH_SHORT).show();
                } else if (Build.VERSION.SDK_INT >= 23) {
                    Toast.makeText(MainActivity.this,
                            "Hãy bật 'Hiển thị trên ứng dụng khác' cho Toyota", Toast.LENGTH_LONG).show();
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        startActivityForResult(intent, REQ_OVERLAY_PERM);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Máy không hỗ trợ màn hình cấp quyền nổi", Toast.LENGTH_SHORT).show();
                    }
                }
            }

            @Override
            public void resetBubblePosition() {
                clampBubbleTranslation(0f, 0f, true);
                Toast.makeText(MainActivity.this, "Đã đưa bong bóng về góc mặc định", Toast.LENGTH_SHORT).show();
            }

            @Override
            public boolean isRightPanelVisible() {
                return rightPanelVisible;
            }

            @Override
            public void setRightPanelVisible(boolean visible) {
                setRightTabsVisible(visible, visible, true);
            }

            @Override
            public boolean isRightTelemetryTabVisible() {
                return showRightTelemetryTab;
            }

            @Override
            public void setRightTelemetryTabVisible(boolean visible) {
                setRightTabsVisible(visible, showRightPlayerTab, true);
            }

            @Override
            public boolean isRightPlayerTabVisible() {
                return showRightPlayerTab;
            }

            @Override
            public void setRightPlayerTabVisible(boolean visible) {
                setRightTabsVisible(showRightTelemetryTab, visible, true);
            }

            @Override
            public void openWallpaperPicker() {
                showWallpaperPickerPage(true, isShowingAppGrid);
            }

            @Override
            public void resetSplitLayoutDefaults() {
                MainActivity.this.resetSplitLayoutDefaults();
            }

            @Override
            public int getCockpitThemeId() {
                return cockpitThemeId;
            }

            @Override
            public void setCockpitThemeId(int themeId) {
                cockpitThemeId = CockpitThemeEngine.clampThemeId(themeId);
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putInt(CockpitThemeEngine.KEY_COCKPIT_THEME, cockpitThemeId)
                        .apply();
                applyCockpitTheme();
                CockpitThemeEngine.ThemeSpec spec = CockpitThemeEngine.getSpec(cockpitThemeId);
                Toast.makeText(MainActivity.this, "Đã chuyển giao diện: " + spec.name, Toast.LENGTH_SHORT).show();
            }

            @Override
            public int getGridIconDp() {
                return preferredGridIconDp;
            }

            @Override
            public void setGridIconDp(int iconDp) {
                preferredGridIconDp = AppGridOrderHelper.clampGridIconDp(iconDp);
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putInt(AppGridOrderHelper.KEY_GRID_ICON_DP, preferredGridIconDp)
                        .apply();
                lastRenderedGridIconDp = -1;
                for (CarPlayTile t : gridTiles) {
                    t.cachedIcon = null;
                }
                if (isShowingAppGrid && !gridTiles.isEmpty()) {
                    setGridPage(currentGridPage, 0);
                }
            }

            @Override
            public boolean isMapDarkStyle() {
                return mapDarkStyle;
            }

            @Override
            public void setMapDarkStyle(boolean dark) {
                mapDarkStyle = dark;
                if (dark) {
                    mapDisplaySettings.mapType = MapDisplaySettings.MAP_TYPE_DARK;
                } else if (mapDisplaySettings.mapType == MapDisplaySettings.MAP_TYPE_DARK) {
                    mapDisplaySettings.mapType = MapDisplaySettings.MAP_TYPE_STANDARD;
                }
                applyAndSaveMapDisplaySettingsInternal();
            }

            @Override
            public boolean isMap3DEnabled() {
                return map3DEnabled;
            }

            @Override
            public void setMap3DEnabled(boolean enabled3D) {
                map3DEnabled = enabled3D;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_MAP_3D, enabled3D)
                        .apply();
                if (bigRouteView != null) bigRouteView.setMode3DEnabled(enabled3D);
                updateMapChromeButtons();
            }

            @Override
            public boolean isMapHeadingUp() {
                return mapHeadingUp;
            }

            @Override
            public void setMapHeadingUp(boolean headingUp) {
                mapHeadingUp = headingUp;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_MAP_HEADING_UP, headingUp)
                        .apply();
                if (bigRouteView != null) bigRouteView.setHeadingUpEnabled(headingUp);
                updateMapChromeButtons();
            }

            @Override
            public boolean isVoiceNavEnabled() {
                return voiceNavEnabled;
            }

            @Override
            public void setVoiceNavEnabled(boolean enabled) {
                voiceNavEnabled = enabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_VOICE_NAV, enabled)
                        .apply();
                updateMapChromeButtons();
                if (!enabled && voiceNavigator != null) {
                    voiceNavigator.stop();
                }
            }

            @Override
            public boolean isOverspeedVoiceEnabled() {
                return overspeedVoiceEnabled;
            }

            @Override
            public void setOverspeedVoiceEnabled(boolean enabled) {
                overspeedVoiceEnabled = enabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_OVERSPEED_VOICE, enabled)
                        .apply();
            }

            @Override
            public boolean isVietmapAlertVoiceEnabled() {
                return vietmapAlertVoiceEnabled;
            }

            @Override
            public void setVietmapAlertVoiceEnabled(boolean enabled) {
                vietmapAlertVoiceEnabled = enabled;
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(KEY_VIETMAP_ALERT_VOICE, enabled)
                        .apply();
            }

            @Override
            public int getVoiceProfile() {
                return voiceProfile;
            }

            @Override
            public void setVoiceProfile(int profile) {
                voiceProfile = VoiceNavigator.clampVoiceProfile(profile);
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putInt(KEY_VOICE_PROFILE, voiceProfile)
                        .apply();
                if (voiceNavigator != null) {
                    voiceNavigator.setVoiceProfile(voiceProfile);
                }
            }

            @Override
            public void previewCameraVoiceSample() {
                warnIfMediaVolumeMuted();
                if (voiceNavigator != null) {
                    voiceNavigator.setVoiceProfile(voiceProfile);
                    voiceNavigator.speakCameraPreviewSample();
                } else {
                    Toast.makeText(MainActivity.this,
                            "Bộ đọc giọng nói đang khởi tạo, thử lại sau giây lát",
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void previewVoiceNavigationSample() {
                warnIfMediaVolumeMuted();
                if (voiceNavigator != null) {
                    voiceNavigator.setVoiceProfile(voiceProfile);
                    voiceNavigator.speakVoiceSample();
                } else {
                    Toast.makeText(MainActivity.this,
                            "Bộ đọc giọng nói đang khởi tạo, thử lại sau giây lát",
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public MapDisplaySettings getMapDisplaySettings() {
                return mapDisplaySettings;
            }

            @Override
            public void applyAndSaveMapDisplaySettings() {
                applyAndSaveMapDisplaySettingsInternal();
            }

            @Override
            public boolean isVirtualNavEnabled() {
                return virtualNavEnabled;
            }

            @Override
            public void setVirtualNavEnabled(boolean enabled) {
                requestVirtualNavEnabled(enabled);
            }

            @Override
            public boolean isAccessibilityBackReady() {
                return CarNavAccessibilityService.isServiceEnabled(MainActivity.this);
            }

            @Override
            public void openAccessibilitySettings() {
                openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS, "Trợ năng (Phím ảo)");
            }

            @Override
            public boolean isBackgroundAudioEnabled() {
                return backgroundAudioEnabled;
            }

            @Override
            public void setBackgroundAudioEnabled(boolean enabled) {
                if (backgroundAudioEnabled != enabled) {
                    toggleBackgroundAudio();
                }
            }

            @Override
            public boolean isBtParallelAudioEnabled() {
                return btParallelAudioEnabled;
            }

            @Override
            public void setBtParallelAudioEnabled(boolean enabled) {
                if (btParallelAudioEnabled != enabled) {
                    toggleBtParallelAudio();
                }
            }

            @Override
            public boolean isRandomNextEnabled() {
                return randomNextEnabled;
            }

            @Override
            public void setRandomNextEnabled(boolean enabled) {
                changeRandomNext(enabled);
            }

            @Override
            public void openBluetoothManager() {
                showBluetoothManagerDialog();
            }

            @Override
            public int getDockWidthDp() {
                return dockWidthDp;
            }

            @Override
            public int getDockItemCount() {
                return customDockKeys.size();
            }

            @Override
            public void openDockCustomizeDialog() {
                MainActivity.this.openDockCustomizeDialog();
            }

            @Override
            public int getSideKeyboardMode() {
                return OneSideKeyboardHelper.savedSide(MainActivity.this);
            }

            @Override
            public void setSideKeyboardMode(int mode) {
                OneSideKeyboardHelper.saveSide(MainActivity.this, mode);
            }

            @Override
            public void openRemoteQrSheet() {
                showRemoteSheet();
            }

            @Override
            public void openDefaultHomePicker() {
                showHomeLauncherMenu();
            }

            @Override
            public void openAndroidSystemSettings() {
                openSettings(Settings.ACTION_SETTINGS, "Hệ thống");
            }

            @Override
            public void openDiagnostics() {
                showDiagnostics();
            }

            @Override
            public String getAppVersionLabel() {
                try {
                    android.content.pm.PackageInfo pInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
                    return "v" + pInfo.versionName + " (Build " + pInfo.versionCode + ")";
                } catch (Exception ignored) {
                    return "v1.91";
                }
            }

            @Override
            public void onRoutePreferencesChanged() {
                MainActivity.this.onRoutePreferencesChanged();
            }

            @Override
            public void onModalDismissed() {
                enableImmersiveMode();
            }
        }
        SettingsModalHelper.show(this, initialTab, new ModalHostBridge());
    }

    private void warnIfMediaVolumeMuted() {
        if (audioManager == null) return;
        try {
            if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                Toast.makeText(MainActivity.this,
                        "Âm lượng đa phương tiện đang ở mức 0 — hãy tăng âm lượng loa",
                        Toast.LENGTH_LONG).show();
            }
        } catch (Throwable ignored) {
        }
    }

    private void requestVirtualNavEnabled(boolean enabled) {
        if (!enabled) {
            applyVirtualNavEnabled(false);
            Toast.makeText(this, "Đã tắt phím ảo bên trái màn hình", Toast.LENGTH_SHORT).show();
            return;
        }
        if (SpeedBubbleService.canDrawSystemOverlay(this)) {
            applyVirtualNavEnabled(true);
            Toast.makeText(this, "Đã bật phím ảo bên trái màn hình!", Toast.LENGTH_SHORT).show();
        } else if (Build.VERSION.SDK_INT >= 23) {
            Toast.makeText(this,
                    "Hãy bật 'Hiển thị trên ứng dụng khác' cho Toyota", Toast.LENGTH_LONG).show();
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivityForResult(intent, REQ_OVERLAY_PERM_VIRTUAL_NAV);
            } catch (Exception e) {
                Toast.makeText(this, "Máy không hỗ trợ màn hình cấp quyền nổi", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void applyVirtualNavEnabled(boolean enabled) {
        virtualNavEnabled = enabled;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_VIRTUAL_NAV_ENABLED, enabled)
                .apply();
        VirtualNavService.syncOverlay(this, enabled);
    }

    private void setSystemSpeedBubbleEnabled(boolean enabled) {
        sysSpeedBubbleEnabled = enabled;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SYS_SPEED_BUBBLE, enabled)
                .apply();
        if (enabled) {
            SpeedBubbleService.syncOverlay(this, false, getDisplaySpeedKmh());
        } else {
            SpeedBubbleService.stopOverlay(this);
        }
    }

    private void bindTelemetryResetAction(int viewId, final String toastMsg, final Runnable resetAction) {
        View btn = findViewById(viewId);
        if (btn == null) return;
        btn.setOnClickListener(v -> {
            resetAction.run();
            tripTracker.saveToPrefs(tripPrefs());
            telemetryDirty = false;
            updateTelemetryStatsUi();
            Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
        });
    }

    /**
     * Số liệu chuyến đi được lưu 15 giây một lần khi xe chạy. Để chung với cài đặt thì mỗi lần lưu là ghi lại cả danh
     * sách nhạc, lịch sử, điểm đến xuống bộ nhớ chậm của đầu xe.
     */
    private SharedPreferences tripPrefs() {
        return getSharedPreferences(TripTelemetryTracker.PREFS_FILE, MODE_PRIVATE);
    }

    private void updateTelemetryStatsUi() {
        setTextIfChanged(txtTripDist, tripTracker.getFormattedTripDistance());
        setTextIfChanged(txtTodayDist, tripTracker.getFormattedTodayDistance());
        setTextIfChanged(txtDriveTime, tripTracker.getFormattedDriveTime());
        setTextIfChanged(txtAvgSpeed, tripTracker.getFormattedAverageSpeed());
    }

    private int getDisplaySpeedKmh() {
        int raw = simulatingRoute ? simSpeedKmh : latestSpeedKmh;
        return TripTelemetryTracker.adjustSpeedWithOffset(raw, gpsSpeedOffsetKmh);
    }

    private int lastUiSpeedKmh = -1;

    private void updateSpeedUi(int rawSpeedKmh) {
        int displaySpeed = TripTelemetryTracker.adjustSpeedWithOffset(rawSpeedKmh, gpsSpeedOffsetKmh);
        if (displaySpeed == lastUiSpeedKmh) {
            return;
        }
        lastUiSpeedKmh = displaySpeed;
        if (carSpeedGauge != null) {
            carSpeedGauge.setSpeed(displaySpeed);
        }
        if (speedBubbleView != null) {
            speedBubbleView.setSpeedData(displaySpeed, false);
        }
        if (mapSpeedSignGauge != null) {
            mapSpeedSignGauge.setTelemetry(displaySpeed, activeSpeedLimitKmh, mapDarkStyle);
        }
        updateMapSpeedLimitStripUi();
        maybeAlertOverspeed(displaySpeed);
        if (sysSpeedBubbleEnabled) {
            SpeedBubbleService.pushSpeed(displaySpeed);
        }
    }

    private final Runnable routeSimTick = new Runnable() {
        @Override
        public void run() {
            if (!simulatingRoute) return;
            RouteResolver.RouteData route = activeRoute;
            if (route == null || route.polyLats == null || route.polyLats.length < 2) {
                stopRouteSimulation();
                return;
            }
            double[] lats = route.polyLats;
            double[] lons = route.polyLons;
            double speedMps = 14.5; // ~52 km/h realistic urban driving
            double distStepM = speedMps * 0.25;

            while (distStepM > 0 && simPolyIdx < lats.length - 1) {
                double segM = RouteResolver.distanceMeters(
                        lats[simPolyIdx], lons[simPolyIdx], lats[simPolyIdx + 1], lons[simPolyIdx + 1]);
                if (segM < 0.5) {
                    simPolyIdx++;
                    simFrac = 0.0;
                    continue;
                }
                double remSegM = segM * (1.0 - simFrac);
                if (distStepM < remSegM) {
                    simFrac += distStepM / segM;
                    distStepM = 0.0;
                } else {
                    distStepM -= remSegM;
                    simPolyIdx++;
                    simFrac = 0.0;
                }
            }

            if (simPolyIdx >= lats.length - 1) {
                simLat = lats[lats.length - 1];
                simLon = lons[lons.length - 1];
                simSpeedKmh = 0;
                updateSpeedUi(0);
                updateRouteProgressFromCarPosition();
                if (voiceNavEnabled && voiceNavigator != null) {
                    voiceNavigator.speakImmediate("Đã đến điểm đích!");
                }
                Toast.makeText(MainActivity.this, "Chạy thử hoàn tất: Đã đến đích!", Toast.LENGTH_SHORT).show();
                stopRouteSimulation();
                return;
            }

            simLat = lats[simPolyIdx] + (lats[simPolyIdx + 1] - lats[simPolyIdx]) * simFrac;
            simLon = lons[simPolyIdx] + (lons[simPolyIdx + 1] - lons[simPolyIdx]) * simFrac;
            float targetBearing = RouteResolver.bearingDeg(
                    lats[simPolyIdx], lons[simPolyIdx], lats[simPolyIdx + 1], lons[simPolyIdx + 1]);
            simBearing = targetBearing;
            simSpeedKmh = 50;

            updateSpeedUi(simSpeedKmh);
            tripTracker.onSimulatedSample(simLat, simLon, simSpeedKmh,
                    System.currentTimeMillis(), fmtDayKey.format(new Date()));
            telemetryDirty = true;
            updateTelemetryStatsUi();
            updateRouteProgressFromCarPosition();
            mainHandler.postDelayed(this, 250L);
        }
    };

    private void toggleRouteSimulation() {
        if (simulatingRoute) {
            stopRouteSimulation();
            return;
        }
        RouteResolver.RouteData route = activeRoute;
        if (route == null || route.polyLats == null || route.polyLats.length < 2) {
            Toast.makeText(this, "Chưa có lộ trình để chạy thử", Toast.LENGTH_SHORT).show();
            return;
        }
        if (routePreviewVisible) {
            showRoutePreviewPanel(false);
        }
        simulatingRoute = true;
        speedLimitStabilityFilter.reset();
        resetTrafficVoiceAlertState();
        simPolyIdx = 0;
        simFrac = 0.0;
        simLat = route.polyLats[0];
        simLon = route.polyLons[0];
        simBearing = RouteResolver.bearingDeg(
                route.polyLats[0], route.polyLons[0], route.polyLats[1], route.polyLons[1]);
        simSpeedKmh = 50;
        tripTracker.resetSimulationAnchor();
        tripTracker.onSimulatedSample(simLat, simLon, simSpeedKmh,
                System.currentTimeMillis(), fmtDayKey.format(new Date()));
        activeStepIndex = 0;
        hasLastTurn = false;
        lastSpokenStepIndex = -1;
        lastSpokenCloseTurn = false;
        if (bigRouteView != null) {
            bigRouteView.resetProgressIndex();
            bigRouteView.recenterOnCar();
        }
        updateSpeedUi(simSpeedKmh);
        updateMapChromeButtons();
        if (voiceNavEnabled && voiceNavigator != null) {
            String startMsg = "Bắt đầu dẫn đường.";
            int firstTurnIdx = VoiceNavigator.findNextActionableStepIndex(route.steps, 1);
            if (firstTurnIdx >= 0) {
                RouteResolver.RouteStep firstTurn = route.steps.get(firstTurnIdx);
                double leadDist = RouteResolver.distanceAlongRouteToStep(
                        firstTurn, route.polyLats, route.polyLons, 0,
                        simLat, simLon, simLat, simLon, true);
                RouteResolver.RouteStep fol = (firstTurnIdx + 1 < route.steps.size())
                        ? route.steps.get(firstTurnIdx + 1) : null;
                startMsg = "Bắt đầu dẫn đường. " + VoiceNavigator.buildDecisiveTurnPrompt(
                        firstTurn, fol, Math.max(leadDist, firstTurn.distanceMeters), false, route.destName);
                lastSpokenStepIndex = firstTurnIdx;
                lastSpokenCloseTurn = false;
                lastSpokenVoiceAtMs = android.os.SystemClock.uptimeMillis();
            }
            voiceNavigator.speakImmediate(startMsg);
        }
        mainHandler.removeCallbacks(routeSimTick);
        mainHandler.post(routeSimTick);
    }

    private void stopRouteSimulation() {
        if (!simulatingRoute) return;
        simulatingRoute = false;
        speedLimitStabilityFilter.reset();
        resetTrafficVoiceAlertState();
        mainHandler.removeCallbacks(routeSimTick);
        tripTracker.resetSimulationAnchor();
        if (telemetryDirty) {
            tripTracker.saveToPrefs(tripPrefs());
            telemetryDirty = false;
        }
        updateSpeedUi(latestSpeedKmh);
        if (mapSpeedSignGauge != null) {
            mapSpeedSignGauge.setTelemetry(getDisplaySpeedKmh(), activeSpeedLimitKmh, mapDarkStyle);
        }
        updateMapChromeButtons();
        syncMapSpeedGaugeLayout(inAppSpeedBubbleEnabled);
        updateRouteProgressFromCarPosition();
    }

    private void maybeSpeakTurnPrompt(int stepIdx, RouteResolver.RouteStep step, double distToStepM) {
        if (!voiceNavEnabled || step == null || voiceNavigator == null) return;
        if (!VoiceNavigator.isActionableVoiceStep(step)) return;

        RouteResolver.RouteData rt = activeRoute;
        RouteResolver.RouteStep follow = (rt != null && rt.steps != null && stepIdx + 1 < rt.steps.size())
                ? rt.steps.get(stepIdx + 1) : null;
        String destName = rt != null ? rt.destName : "";
        int alertM = (mapDisplaySettings != null ? mapDisplaySettings.turnAlertDistMeters : 50);
        boolean isArrive = "arrive".equalsIgnoreCase(step.maneuverType);
        double closeThresholdM = isArrive ? Math.max(45.0, alertM) : alertM;
        double preWarnThresholdM = isArrive ? 180.0 : 320.0;
        long nowMs = android.os.SystemClock.uptimeMillis();

        if (distToStepM <= closeThresholdM && (stepIdx != lastSpokenStepIndex || !lastSpokenCloseTurn)) {
            lastSpokenStepIndex = stepIdx;
            lastSpokenCloseTurn = true;
            lastSpokenVoiceAtMs = nowMs;
            voiceNavigator.speakImmediate(
                    VoiceNavigator.buildDecisiveTurnPrompt(step, follow, distToStepM, true, destName));
        } else if (stepIdx != lastSpokenStepIndex && distToStepM <= preWarnThresholdM
                && (nowMs - lastSpokenVoiceAtMs) >= 2800L) {
            lastSpokenStepIndex = stepIdx;
            lastSpokenCloseTurn = false;
            lastSpokenVoiceAtMs = nowMs;
            voiceNavigator.speak(
                    VoiceNavigator.buildDecisiveTurnPrompt(step, follow, distToStepM, false, destName));
        }
    }

    private void toggleBackgroundAudio() {
        backgroundAudioEnabled = !backgroundAudioEnabled;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BG_AUDIO, backgroundAudioEnabled)
                .apply();
        updateBgAudioButtonUi();
        syncBackgroundAudioService(isAnyPlaying());
        refreshRemoteSnapshot();
        Toast.makeText(this, backgroundAudioEnabled
                ? "Phát nền BẬT: Nhạc giữ nguyên khi thoát app / mở app khác"
                : "Phát nền TẮT: Tự tạm dừng khi rời màn hình", Toast.LENGTH_SHORT).show();
    }

    private void updateBgAudioButtonUi() {
        if (btnBgAudio == null) return;
        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        btnBgAudio.setText("Nền");
        btnBgAudio.setTextColor(backgroundAudioEnabled ? s.accent : s.textMuted);
        btnBgAudio.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                this,
                backgroundAudioEnabled ? s.accentSoft : s.subCardBg,
                s.subCardPressed,
                backgroundAudioEnabled ? s.accent : s.subCardStroke,
                11));
    }

    private void toggleBtParallelAudio() {
        btParallelAudioEnabled = !btParallelAudioEnabled;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BT_PARALLEL_AUDIO, btParallelAudioEnabled)
                .apply();
        if (btParallelAudioEnabled) {
            releaseAudioFocusOnly();
            initSteeringWheelSessionOnly();
        } else if (isAnyPlaying()) {
            claimSteeringWheelMediaFocus();
        }
        updateBtMixButtonUi();
        syncBackgroundAudioService(isAnyPlaying());
        Toast.makeText(this, btParallelAudioEnabled
                ? "Mix Bluetooth BẬT: Nhạc + Bluetooth ĐT chạy song song & tự nhỏ mượt khi BT báo"
                : "Mix Bluetooth TẮT: Giữ tiếng độc quyền, tự dừng nếu nguồn khác chen vào",
                Toast.LENGTH_SHORT).show();
    }

    private void updateBtMixButtonUi() {
        if (btnBtMix == null) return;
        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        int activeColor = s.isLight ? 0xFF059669 : 0xFF4ADE80;
        btnBtMix.setText("Mix BT");
        btnBtMix.setTextColor(btParallelAudioEnabled ? activeColor : s.textMuted);
        btnBtMix.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                this,
                btParallelAudioEnabled ? (s.isLight ? 0x1F059669 : 0x264ADE80) : s.subCardBg,
                s.subCardPressed,
                btParallelAudioEnabled ? activeColor : s.subCardStroke,
                11));
    }

    private void applyCockpitTheme() {
        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);

        // 1. Left CarPlay Dock
        if (dockPanel != null) {
            dockPanel.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(
                    this, s.dockBg, s.dockStroke, 20));
        }
        if (txtClock != null) {
            txtClock.setTextColor(s.dockClockColor);
        }
        if (signalStatusView != null) {
            signalStatusView.setInkColor(s.dockSignalColor);
        }
        iconHomeGrid = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SQUARE_HOME, 30, s.dockClockColor);
        iconHomeDash = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DASHBOARD, 30, s.dockClockColor);
        if (btnCarPlayHome != null) {
            btnCarPlayHome.setBackgroundDrawable(CockpitThemeEngine.makeOval(
                    this, s.homeBtnBg, s.subCardPressed, s.homeBtnStroke));
            btnCarPlayHome.setImageDrawable((isShowingAppGrid || isShowingWallpaperPicker) ? iconHomeDash : iconHomeGrid);
        }

        // 2. Main Media Container & Top Toolbar
        if (cardMedia != null) {
            cardMedia.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.panelBg, s.panelStroke, 18));
        }
        if (cardMap != null) {
            cardMap.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(
                    this, mapDarkStyle ? 0xFF141826 : 0xFF1E293B, s.panelStroke, 16));
        }
        if (txtDualSplitBadge != null) {
            txtDualSplitBadge.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(
                    this, 0xE611141C, s.accent, 14));
        }
        if (btnMediaPaneDragGrip != null) {
            btnMediaPaneDragGrip.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, s.subCardBg, s.subCardPressed, s.subCardStroke, 12));
        }
        if (imgMediaPaneGrip != null) {
            imgMediaPaneGrip.setImageDrawable(CarPlayIcons.createGlyph(
                    this, CarPlayIcons.GLYPH_DRAG_GRIP, 13, s.textSecondary));
        }
        if (imgMediaPaneSwap != null) {
            imgMediaPaneSwap.setImageDrawable(CarPlayIcons.createGlyph(
                    this, CarPlayIcons.GLYPH_SWAP_PANES, 14, s.accent));
        }
        if (txtVideoStatus != null) txtVideoStatus.setTextColor(s.textPrimary);
        if (btnMediaBack != null) {
            btnMediaBack.setBackgroundDrawable(CockpitThemeEngine.makeOval(this, s.subCardBg, s.subCardPressed, s.subCardStroke));
            btnMediaBack.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_BACK_ARROW, 21, s.textPrimary));
        }
        if (btnShowResults != null) {
            btnShowResults.setBackgroundDrawable(CockpitThemeEngine.makeOval(this, s.subCardBg, s.subCardPressed, s.subCardStroke));
            btnShowResults.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_PLAYLIST, 19, s.textPrimary));
        }
        if (btnYtTopHome != null) {
            btnYtTopHome.setBackgroundDrawable(CockpitThemeEngine.makeOval(this, s.subCardBg, s.subCardPressed, s.subCardStroke));
            btnYtTopHome.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HOME, 19, s.textPrimary));
        }
        updateRightPanelToggleButtonUi();
        iconTopDownloadIdle = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 19, s.textPrimary);
        iconTopDownloadBusy = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 19, s.accent);
        iconStageDownloadIdle = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 21, s.textPrimary);
        iconStageDownloadBusy = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_DOWNLOAD, 21, s.accent);
        if (btnYtDownloadUsb != null) {
            btnYtDownloadUsb.setBackgroundDrawable(CockpitThemeEngine.makeOval(this, s.subCardBg, s.subCardPressed, s.subCardStroke));
            btnYtDownloadUsb.setImageDrawable(ytDownloadInProgress ? iconTopDownloadBusy : iconTopDownloadIdle);
        }

        // 3. SoundCloud Dark YouTube Home Hub & Navigation Rail (always dark #FF111214 regardless of Cockpit theme)
        final int scBg = 0xFF111214;
        final int scRailBg = 0xFF17191D;
        final int scCardBg = 0xFF181A1F;
        final int scPillBg = 0xFF23252A;
        final int scPillPressed = 0xFF32353D;
        final int scStroke = 0xFF32353B;
        final int scOrange = 0xFFFF5500;
        final int scTextPrimary = 0xFFF5F6F8;
        final int scTextSecondary = 0xFF8E929B;

        if (layoutIdleWelcome != null) {
            layoutIdleWelcome.setBackgroundColor(scBg);
        }
        View scrollNav = findViewById(R.id.scrollYtNavRail);
        if (scrollNav != null) {
            scrollNav.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, scRailBg, scStroke, 14));
        }
        TextView txtBrand = findViewById(R.id.txtYtBrandLabel);
        if (txtBrand != null) txtBrand.setTextColor(scTextPrimary);
        View div1 = findViewById(R.id.dividerYtNav1);
        if (div1 != null) div1.setBackgroundColor(0x1EFFFFFF);
        View div2 = findViewById(R.id.dividerYtNav2);
        if (div2 != null) div2.setBackgroundColor(0x1EFFFFFF);
        if (txtYtNavYouHeader != null) txtYtNavYouHeader.setTextColor(scTextPrimary);
        if (imgYtNavHome != null) {
            imgYtNavHome.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HOME, 22, scTextPrimary));
        }
        if (imgYtNavHistory != null) {
            imgYtNavHistory.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HISTORY, 21, scTextSecondary));
        }
        if (imgYtNavPlaylist != null) {
            imgYtNavPlaylist.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_PLAYLIST, 21, scTextSecondary));
        }
        if (imgYtNavFavorite != null) {
            imgYtNavFavorite.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HEART_FILLED, 20, scOrange));
        }
        if (imgYtNavChannel != null) {
            imgYtNavChannel.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_CHANNEL, 21, scTextSecondary));
        }
        if (imgYtNavLocal != null) {
            imgYtNavLocal.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_LOCAL, 21, scOrange));
        }
        updateYouTubeNavHighlights();

        if (cardYtUpNext != null) {
            cardYtUpNext.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(
                    this, scCardBg, 0x40FF5500, 12));
        }
        View dotUpNext = findViewById(R.id.dotUpNext);
        if (dotUpNext != null) dotUpNext.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, scOrange, 0, 4));
        if (txtUpNextEyebrow != null) txtUpNextEyebrow.setTextColor(scOrange);
        if (txtUpNextTitle != null) txtUpNextTitle.setTextColor(scTextPrimary);
        if (txtUpNextSub != null) txtUpNextSub.setTextColor(scTextSecondary);

        iconUpNextPlayDark = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PLAY, 20, scBg);
        iconUpNextPauseDark = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PAUSE, 20, scBg);
        if (btnUpNextPlay != null) {
            btnUpNextPlay.setBackgroundDrawable(CockpitThemeEngine.makeOval(this, 0xFFFFFFFF, scPillPressed, 0));
        }
        if (txtWelcomeFeedHeader != null) txtWelcomeFeedHeader.setTextColor(scTextPrimary);
        if (btnYtActionSecondary != null) {
            btnYtActionSecondary.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, scPillBg, scPillPressed, scStroke, 12));
            btnYtActionSecondary.setTextColor(scTextPrimary);
        }
        if (btnYtActionPrimary != null) {
            btnYtActionPrimary.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, scPillBg, scPillPressed, 0x55FF5500, 12));
            btnYtActionPrimary.setTextColor(scOrange);
        }
        renderWelcomeSearchChips();

        // 4. SoundCloud Dark Search Results & Keyword Suggest Panels
        if (layoutSearchResults != null) {
            layoutSearchResults.setBackgroundColor(scBg);
        }
        View scrollTabs = findViewById(R.id.scrollSearchTabBar);
        if (scrollTabs != null) {
            scrollTabs.setBackgroundColor(scBg);
        }
        View tabBar = findViewById(R.id.layoutSearchTabBar);
        if (tabBar != null) {
            tabBar.setBackgroundColor(scBg);
        }
        View divTabs = findViewById(R.id.dividerSearchTabs);
        if (divTabs != null) divTabs.setBackgroundColor(0x1EFFFFFF);
        if (txtResultsHeader != null) {
            txtResultsHeader.setBackgroundColor(scBg);
            txtResultsHeader.setTextColor(scTextPrimary);
        }
        if (btnClearHistory != null) {
            btnClearHistory.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, scPillBg, scPillPressed, scStroke, 14));
            btnClearHistory.setTextColor(scOrange);
        }
        if (btnBackToAudioStage != null) {
            btnBackToAudioStage.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, scOrange, scOrange, 0, 14));
            btnBackToAudioStage.setTextColor(0xFFFFFFFF);
        }
        View btnCloseSearchView = findViewById(R.id.btnCloseSearch);
        if (btnCloseSearchView instanceof Button) {
            btnCloseSearchView.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, scPillBg, scPillPressed, scStroke, 14));
            ((Button) btnCloseSearchView).setTextColor(scTextPrimary);
        }
        refreshSearchPanelList();

        View suggestCard = findViewById(R.id.layoutYtSuggestResults);
        if (suggestCard != null) {
            int sugFill = s.isLight ? 0xFFF8FAFC : 0xFF0E121B;
            int sugStroke = s.isLight ? 0x440F172A : 0x55FFFFFF;
            suggestCard.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, sugFill, sugStroke, 16));
        }
        TextView txtSuggestHdr = findViewById(R.id.txtYtSuggestHeader);
        if (txtSuggestHdr != null) txtSuggestHdr.setTextColor(s.accent);
        View btnCloseSug = findViewById(R.id.btnCloseYtSuggest);
        if (btnCloseSug instanceof Button) {
            btnCloseSug.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, s.subCardBg, s.subCardPressed, s.subCardStroke, 12));
            ((Button) btnCloseSug).setTextColor(s.textSecondary);
        }
        View listSug = findViewById(R.id.listYtSuggestResults);
        if (listSug instanceof android.widget.ListView) {
            ((android.widget.ListView) listSug).setDivider(new android.graphics.drawable.ColorDrawable(s.hairlineColor));
            ((android.widget.ListView) listSug).setDividerHeight(1);
        }

        // 5. Audio Stage & Search Bar
        if (layoutAudioStage != null) {
            layoutAudioStage.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        }
        if (txtAudioStageTitle != null) txtAudioStageTitle.setTextColor(s.textPrimary);
        if (txtAudioStageSub != null) txtAudioStageSub.setTextColor(s.textSecondary);
        if (txtStageTimeCur != null) txtStageTimeCur.setTextColor(s.textMuted);
        if (txtStageTimeDur != null) txtStageTimeDur.setTextColor(s.textMuted);
        if (btnStagePrev != null) btnStagePrev.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PREV, 26, s.textPrimary));
        if (btnStageRew != null) btnStageRew.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_BACK_15, 30, s.textPrimary));
        if (btnStageFwd != null) btnStageFwd.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_FWD_15, 30, s.textPrimary));
        if (btnStageNext != null) btnStageNext.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_NEXT, 26, s.textPrimary));
        if (btnAudioOpenList != null) {
            btnAudioOpenList.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_PLAYLIST, 21, s.textPrimary));
            btnAudioOpenList.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
        }
        if (btnAudioHistory != null) {
            btnAudioHistory.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HISTORY, 21, s.textPrimary));
            btnAudioHistory.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
        }
        if (btnAudioChannel != null) {
            btnAudioChannel.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_MORE, 21, s.textPrimary));
            btnAudioChannel.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
        }
        if (btnAudioFavorite != null) {
            btnAudioFavorite.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
        }
        if (btnAudioDownloadUsb != null) {
            btnAudioDownloadUsb.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, s.subCardBg, s.subCardPressed, s.subCardStroke, 14));
        }

        iconShuffleOn = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SHUFFLE, 21, s.accent);
        iconShuffleOff = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SHUFFLE, 21, s.textMuted);
        iconFavOn = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HEART_FILLED, 21, s.accent);
        iconFavOff = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_YT_HEART_OUTLINE, 21, s.textPrimary);

        iconDashPlayWhite = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PLAY, 25, s.playCircleInk);
        iconDashPauseWhite = CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PAUSE, 25, s.playCircleInk);
        if (btnStagePlayPause != null) {
            btnStagePlayPause.setBackgroundDrawable(CockpitThemeEngine.makeOval(this, s.playCircleBg, s.subCardPressed, 0));
        }

        View searchPill = findViewById(R.id.layoutSearchBarPill);
        if (searchPill != null) {
            searchPill.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.searchBg, s.searchStroke, 20));
        }
        if (edtVideoId != null) {
            edtVideoId.setTextColor(s.textPrimary);
            edtVideoId.setHintTextColor(s.textMuted);
        }
        View btnClear = findViewById(R.id.btnClearSearch);
        if (btnClear instanceof Button) {
            ((Button) btnClear).setTextColor(s.textSecondary);
        }
        updateKeyboardModeButtonUi();
        if (btnPlay != null && (!searchBarInMapMode || dualAppMode)) {
            btnPlay.setTextColor(s.accentInk);
            btnPlay.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, s.accent, s.accent, 0, 18));
        }
        if (imgSearchGlyph != null && (!searchBarInMapMode || dualAppMode)) {
            imgSearchGlyph.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SEARCH, 20, s.accent));
        }

        // 6. Right Top Bento Telemetry Card
        if (telemetryCard != null) {
            telemetryCard.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.panelBg, s.panelStroke, 18));
        }
        if (txtGpsStatus != null) txtGpsStatus.setTextColor(s.textSecondary);
        if (btnDashOpenMap instanceof Button) {
            btnDashOpenMap.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(this, s.accent, s.accent, 0, 14));
            ((Button) btnDashOpenMap).setTextColor(s.accentInk);
        }
        if (carSpeedGauge != null) {
            carSpeedGauge.setThemeSpec(s);
        }
        int[] resetIds = new int[]{R.id.resetTripIcon, R.id.resetTodayIcon, R.id.resetDriveIcon, R.id.resetAvgIcon};
        for (int id : resetIds) {
            View rv = findViewById(id);
            if (rv instanceof ResetCircleView) {
                ((ResetCircleView) rv).setThemeColor(s.accent);
            }
        }
        int[] tileIds = new int[]{R.id.btnResetTripDist, R.id.btnResetTodayDist, R.id.btnResetDriveTime, R.id.btnResetAvgSpeed};
        for (int id : tileIds) {
            View tile = findViewById(id);
            if (tile != null) {
                tile.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                        this, s.subCardBg, s.subCardPressed, s.subCardStroke, 11));
            }
        }
        int[] lblIds = new int[]{R.id.lblTripDist, R.id.lblTodayDist, R.id.lblDriveTime, R.id.lblAvgSpeed};
        for (int id : lblIds) {
            TextView tv = findViewById(id);
            if (tv != null) tv.setTextColor(s.accent);
        }
        if (txtTripDist != null) txtTripDist.setTextColor(s.textPrimary);
        if (txtTodayDist != null) txtTodayDist.setTextColor(s.textPrimary);
        if (txtDriveTime != null) txtDriveTime.setTextColor(s.textPrimary);
        if (txtAvgSpeed != null) txtAvgSpeed.setTextColor(s.textPrimary);

        View remoteCard = findViewById(R.id.btnRemoteCard);
        if (remoteCard != null) {
            remoteCard.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, s.subCardBg, s.subCardPressed, s.subCardStroke, 11));
        }
        TextView remoteTitle = findViewById(R.id.txtRemoteTitle);
        if (remoteTitle != null) remoteTitle.setTextColor(s.textPrimary);
        if (txtRemoteHint != null) txtRemoteHint.setTextColor(s.accent);
        TextView qrBadge = findViewById(R.id.txtRemoteQrBadge);
        if (qrBadge != null) {
            qrBadge.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.accentSoft, s.subCardStroke, 9));
            qrBadge.setTextColor(s.accent);
        }
        ImageView remoteChev = findViewById(R.id.imgRemoteChevron);
        if (remoteChev != null) {
            remoteChev.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_CHEVRON, 14, s.textMuted));
        }

        // 7. Right Bottom Now Playing Card & Seekbars
        if (cardNowPlaying != null) {
            cardNowPlaying.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.panelBg, s.panelStroke, 18));
        }
        View dotNp = findViewById(R.id.dotNowPlayingHeader);
        if (dotNp != null) dotNp.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.accentSecondary, 0, 4));
        TextView lblNp = findViewById(R.id.lblNowPlayingHeader);
        if (lblNp != null) lblNp.setTextColor(s.accentSecondary);
        if (btnBtMix != null) {
            btnBtMix.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, s.subCardBg, s.subCardPressed, s.subCardStroke, 11));
        }
        if (btnBgAudio != null) {
            btnBgAudio.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                    this, s.subCardBg, s.subCardPressed, s.subCardStroke, 11));
        }
        updateBtMixButtonUi();
        updateBgAudioButtonUi();
        if (txtNowPlayingTitle != null) txtNowPlayingTitle.setTextColor(s.textPrimary);
        if (txtNowPlayingSub != null) txtNowPlayingSub.setTextColor(s.textSecondary);
        if (txtTimeCur != null) txtTimeCur.setTextColor(s.textSecondary);
        if (txtTimeDur != null) txtTimeDur.setTextColor(s.textSecondary);
        if (btnDashPrev != null) btnDashPrev.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_PREV, 24, s.textSecondary));
        if (btnDashNext != null) btnDashNext.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_NEXT, 24, s.textSecondary));
        if (btnDashRew != null) btnDashRew.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_BACK_15, 28, s.textSecondary));
        if (btnDashFwd != null) btnDashFwd.setImageDrawable(CarPlayIcons.createGlyph(this, CarPlayIcons.GLYPH_SKIP_FWD_15, 28, s.textSecondary));
        if (btnDashPlayPause != null) {
            btnDashPlayPause.setBackgroundDrawable(CockpitThemeEngine.makeOval(this, s.playCircleBg, s.subCardPressed, 0));
        }
        int[] presetIds = new int[]{R.id.btnPresetVpop, R.id.btnPresetRemix, R.id.btnPresetChill, R.id.btnPresetBolero};
        for (int id : presetIds) {
            View pv = findViewById(id);
            if (pv instanceof Button) {
                pv.setBackgroundDrawable(CockpitThemeEngine.makeInteractiveRect(
                        this, s.subCardBg, s.subCardPressed, s.subCardStroke, 10));
                ((Button) pv).setTextColor(s.textPrimary);
            }
        }
        styleThemedSeekBar(progressNowPlaying, s);
        styleThemedSeekBar(progressAudioStage, s);

        if (kbLeftSlot != null) {
            kbLeftSlot.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.panelBg, s.panelStroke, 18));
        }
        if (kbRightSlot != null) {
            kbRightSlot.setBackgroundDrawable(CockpitThemeEngine.makeRoundedRect(this, s.panelBg, s.panelStroke, 18));
        }

        if (welcomeFeedAdapter != null) welcomeFeedAdapter.setThemeSpec(s);
        if (searchAdapter != null) searchAdapter.setThemeSpec(s);
        updateMapChromeButtons();
        updateAudioStageUi();
        updateNowPlayingUi();
    }

    private void styleThemedSeekBar(SeekBar sb, CockpitThemeEngine.ThemeSpec s) {
        if (sb == null || s == null) return;
        float radius = CarPlayIcons.dp(this, 2);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(s.isLight ? 0x260F172A : 0x36FFFFFF);
        bg.setCornerRadius(radius);

        GradientDrawable sec = new GradientDrawable();
        sec.setColor(s.isLight ? 0x1E0F172A : 0x24FFFFFF);
        sec.setCornerRadius(radius);
        ClipDrawable secClip = new ClipDrawable(sec, android.view.Gravity.LEFT, ClipDrawable.HORIZONTAL);

        GradientDrawable prog = new GradientDrawable();
        prog.setColor(s.accent);
        prog.setCornerRadius(radius);
        ClipDrawable clip = new ClipDrawable(prog, android.view.Gravity.LEFT, ClipDrawable.HORIZONTAL);

        LayerDrawable ld = new LayerDrawable(new Drawable[]{bg, secClip, clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.secondaryProgress);
        ld.setId(2, android.R.id.progress);
        sb.setProgressDrawable(ld);

        int thumbPx = CarPlayIcons.dp(this, 12);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setSize(thumbPx, thumbPx);
        thumb.setColor(0xFFFFFFFF);
        thumb.setStroke(Math.max(1, CarPlayIcons.dp(this, 1)), s.isLight ? s.accent : 0x44000000);
        sb.setThumb(thumb);
        sb.setThumbOffset(thumbPx / 2);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
            sb.setSplitTrack(false);
        }
        sb.invalidate();
        sb.requestLayout();
    }

    /** Đổi những gì người lái gõ hoặc chọn thành tọa độ. */
    private RouteResolver.RouteQuery resolveRouteQueryBlocking(
            String originQuery,
            String viaQuery,
            double destLat,
            double destLon,
            String destName,
            String destQuery) throws Exception {
        if (routeResolver == null) {
            throw new Exception("Bộ định tuyến đang khởi tạo, vui lòng thử lại");
        }
        double dLat = destLat;
        double dLon = destLon;
        String dName = destName != null ? destName.trim() : "";
        if (!RouteResolver.isValidCoordinate(dLat, dLon)) {
            if (destQuery == null || destQuery.trim().isEmpty()) {
                throw new Exception("Chưa có điểm đến hợp lệ");
            }
            RouteResolver.PlaceResult urlPlace = routeResolver.resolveUrlLocationBlocking(destQuery.trim());
            if (urlPlace != null) {
                dLat = urlPlace.lat;
                dLon = urlPlace.lon;
                if (dName.isEmpty()) dName = urlPlace.name;
            }
        }

        double oLat;
        double oLon;
        String oName;
        if (originQuery != null && !originQuery.trim().isEmpty()
                && !RouteResolver.isCurrentLocationQuery(originQuery)) {
            List<RouteResolver.PlaceResult> origins = routeResolver.searchPlacesBlocking(
                    originQuery.trim(), lastCarLat, lastCarLon, hasLastGpsFix);
            if (origins.isEmpty()) {
                throw new Exception("Không tìm thấy điểm đi: " + originQuery);
            }
            RouteResolver.PlaceResult o = origins.get(0);
            oLat = o.lat;
            oLon = o.lon;
            oName = o.name;
        } else {
            if (!hasLastGpsFix || !RouteResolver.isValidCoordinate(lastCarLat, lastCarLon)) {
                seedLastKnownLocation();
            }
            if (hasLastGpsFix && RouteResolver.isValidCoordinate(lastCarLat, lastCarLon)) {
                oLat = lastCarLat;
                oLon = lastCarLon;
                oName = "Vị trí xe";
            } else if (simulatingRoute && RouteResolver.isValidCoordinate(simLat, simLon)) {
                oLat = simLat;
                oLon = simLon;
                oName = "Vị trí xe";
            } else {
                throw new Exception("Đầu xe chưa khóa được GPS — hãy nhập Điểm đi hoặc ra chỗ thoáng");
            }
        }

        double viaLat = Double.NaN;
        double viaLon = Double.NaN;
        String viaName = "";
        if (viaQuery != null && !viaQuery.trim().isEmpty()) {
            List<RouteResolver.PlaceResult> vias = routeResolver.searchPlacesBlocking(
                    viaQuery.trim(), oLat, oLon, true);
            if (vias.isEmpty()) {
                throw new Exception("Không tìm thấy điểm đi qua: " + viaQuery);
            }
            RouteResolver.PlaceResult v = vias.get(0);
            viaLat = v.lat;
            viaLon = v.lon;
            viaName = v.name;
        }

        if (!RouteResolver.isValidCoordinate(dLat, dLon)) {
            List<RouteResolver.PlaceResult> dests = routeResolver.searchPlacesBlocking(
                    destQuery.trim(), oLat, oLon, true);
            if (dests.isEmpty()) {
                throw new Exception("Không tìm thấy điểm đến");
            }
            RouteResolver.PlaceResult d = dests.get(0);
            dLat = d.lat;
            dLon = d.lon;
            if (dName.isEmpty()) dName = d.name;
        }
        if (dName.isEmpty()) dName = String.format(Locale.US, "%.4f, %.4f", dLat, dLon);

        return new RouteResolver.RouteQuery(oLat, oLon, oName, viaLat, viaLon, viaName,
                dLat, dLon, dName, mapDisplaySettings.toRouteOptions());
    }

    private interface RouteQuerySource {
        RouteResolver.RouteQuery get() throws Exception;
    }

    /** Một lần tìm đường: có đường đầu tiên là hiện ngay, lựa chọn tìm được sau thì thêm vào danh sách đang xem. */
    private final class RouteSearch implements RouteResolver.RouteListener {
        private static final long PHONE_WAITS_FOR_MORE_MS = 2_500L;

        private final int id = routeSearchIds.incrementAndGet();
        private final boolean showPreview;
        private final boolean openMap;
        /** Danh sách đang hiện; chỉ luồng giao diện dùng. */
        private List<RouteResolver.RouteData> shown;
        private volatile boolean dropped;
        private volatile boolean askedByPhone;
        // Ba biến dưới dành cho điện thoại đang chờ câu trả lời, do khóa của đối tượng này bảo vệ.
        private List<RouteResolver.RouteData> latest;
        private boolean finished;
        private Exception failure;

        RouteSearch(boolean showPreview, boolean openMap) {
            this.showPreview = showPreview;
            this.openMap = openMap;
        }

        void start(final RouteQuerySource source) {
            CarThreads.start("route-find", CarThreads.WAITED_FOR, () -> {
                Exception error = null;
                try {
                    RouteResolver.RouteQuery query = source.get();
                    if (isLatest()) routeResolver.findRoutes(query, this);
                } catch (Exception e) {
                    error = e;
                } catch (OutOfMemoryError e) {
                    error = new Exception("Máy thiếu bộ nhớ khi tìm đường, hãy thử lại");
                }
                final Exception why = error;
                synchronized (this) {
                    finished = true;
                    failure = why;
                    notifyAll();
                }
                mainHandler.post(() -> onFinished(why));
            });
        }

        private boolean isLatest() {
            return id == routeSearchIds.get();
        }

        @Override
        public boolean onRoutes(final List<RouteResolver.RouteData> routes, final boolean complete) {
            synchronized (this) {
                latest = routes;
                finished |= complete;
                notifyAll();
            }
            mainHandler.post(() -> show(routes, complete));
            return !dropped && isLatest();
        }

        private void show(List<RouteResolver.RouteData> routes, boolean complete) {
            // Đã tìm nơi khác, đã hủy lộ trình hoặc xe đã được tính lại đường thì kết quả này không còn dùng nữa.
            if (dropped || isFinishing() || !isLatest() || (shown != null && candidateRoutes != shown)) {
                dropped = true;
                return;
            }
            boolean first = shown == null;
            shown = routes;
            routeSearchAddingMore = !complete;
            if (!first) {
                refreshShownRoutes(routes);
                return;
            }
            setRouteSearchWaiting(false);
            candidateRoutes = routes;
            selectedRouteIndex = 0;
            RouteResolver.RouteData best = routes.get(0);
            saveRecentDestPlace(new RouteResolver.PlaceResult(
                    best.destName,
                    best.roadSummary.isEmpty() ? "Điểm đến gần đây" : best.roadSummary,
                    best.destLat, best.destLon));
            applyRoutesOnMainThread(routes, 0, false, showPreview);
            if (openMap && !isRouteExpanded) setRouteExpanded(true);
            surfaceRouteNoticeIfPresent();
        }

        private void onFinished(Exception error) {
            if (isFinishing() || !isLatest()) return;
            boolean wasAddingMore = routeSearchAddingMore;
            routeSearchAddingMore = false;
            setRouteSearchWaiting(false);
            if (error != null && !askedByPhone) {
                String msg = error.getMessage() != null ? error.getMessage() : "Không tìm được đường";
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
            }
            if (routePreviewVisible && (wasAddingMore || error != null)) renderRoutePickerPanel();
        }

        /** Điện thoại chỉ nhận một câu trả lời, nên có đường đầu tiên rồi thì đợi thêm một chút cho đủ lựa chọn. */
        synchronized List<RouteResolver.RouteData> await() throws Exception {
            askedByPhone = true;
            long answerAt = Long.MAX_VALUE;
            while (!finished) {
                long now = android.os.SystemClock.uptimeMillis();
                if (latest != null && answerAt == Long.MAX_VALUE) answerAt = now + PHONE_WAITS_FOR_MORE_MS;
                if (now >= answerAt) break;
                wait(answerAt == Long.MAX_VALUE ? 0L : answerAt - now);
            }
            if (latest != null) return latest;
            throw failure != null ? failure : new Exception("Đã có lần tìm đường khác thay cho lần này");
        }
    }

    /** Nút tìm kiếm trên bản đồ báo đang tìm đường, để người lái biết máy đã nhận lệnh. */
    private void setRouteSearchWaiting(boolean waiting) {
        routeSearchWaiting = waiting;
        updateMapSearchLabel();
        if (waiting && routePreviewVisible && txtPickerRouteCount != null) {
            txtPickerRouteCount.setText("Đang tìm đường…");
        }
    }

    private void updateMapSearchLabel() {
        setTextIfChanged((TextView) findViewById(R.id.txtMapSearchLabel),
                routeSearchWaiting ? "Đang tìm đường…" : mapSearchLabelShort ? "Tìm" : "Tìm kiếm");
    }

    private String buildRouteResponseJson(List<RouteResolver.RouteData> routes, int selIdx) throws Exception {
        RouteResolver.RouteData route = routes.get(selIdx);
        String summary = RouteResolver.formatDistance(route.totalDistanceMeters)
                + " • " + RouteResolver.formatEta(route.totalDurationSec);

        JSONArray routesArr = new JSONArray();
        for (int i = 0; i < routes.size(); i++) {
            RouteResolver.RouteData rt = routes.get(i);
            JSONObject ro = new JSONObject();
            ro.put("index", i);
            ro.put("active", i == selIdx);
            ro.put("summary", RouteResolver.formatDistance(rt.totalDistanceMeters)
                    + " • " + RouteResolver.formatEta(rt.totalDurationSec));
            ro.put("roads", rt.roadSummary);
            ro.put("strategy", rt.strategyTag != null ? rt.strategyTag : "");
            ro.put("provider", rt.providerTag != null ? rt.providerTag : "");
            ro.put("hasExpressway", rt.hasExpressway);
            ro.put("hasToll", rt.hasToll);
            routesArr.put(ro);
        }

        JSONArray stepsArr = new JSONArray();
        for (RouteResolver.RouteStep st : route.steps) {
            JSONObject so = new JSONObject();
            so.put("arrow", RouteResolver.maneuverArrow(st.maneuverType, st.modifier));
            so.put("text", st.instructionVi);
            so.put("dist", RouteResolver.formatDistance(st.distanceMeters));
            stepsArr.put(so);
        }

        JSONObject res = new JSONObject();
        res.put("ok", true);
        res.put("dest", route.destName);
        res.put("selectedIndex", selIdx);
        res.put("summary", summary);
        res.put("strategy", route.strategyTag != null ? route.strategyTag : "");
        res.put("provider", route.providerTag != null ? route.providerTag : "");
        res.put("routes", routesArr);
        res.put("steps", stepsArr);
        return res.toString();
    }

    private void applyRoutesOnMainThread(List<RouteResolver.RouteData> routes, int selIdx) {
        applyRoutesOnMainThread(routes, selIdx, false, false);
    }

    private void applyRoutesOnMainThread(List<RouteResolver.RouteData> routes, int selIdx, boolean isReroute) {
        applyRoutesOnMainThread(routes, selIdx, isReroute, false);
    }

    private void applyRoutesOnMainThread(
            List<RouteResolver.RouteData> routes, int selIdx, boolean isReroute, boolean showPreview) {
        if (routes == null || routes.isEmpty()) return;
        int idx = Math.max(0, Math.min(routes.size() - 1, selIdx));
        selectedRouteIndex = idx;
        RouteResolver.RouteData route = routes.get(idx);
        activeRoute = route;
        activeStepIndex = 0;
        if (!isReroute) {
            routeSessionGen++;
            rerouteInProgress = false;
            lastRerouteFailed = false;
            lastRouteProjSegIdx = 0;
            viaStopCompleted = false;
            boolean atOrigin = "Vị trí xe".equals(route.originName)
                    || (hasLastGpsFix && RouteResolver.distanceMeters(lastCarLat, lastCarLon, route.originLat, route.originLon) <= 120.0);
            resetOffRouteTracking(atOrigin || !hasLastGpsFix);
        } else {
            lastRerouteFailed = false;
            lastRouteProjSegIdx = 0;
            resetOffRouteTracking(true);
        }

        if (!isReroute && layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE) {
            hideRemoteSheet();
        }
        if (layoutHudNavCenter != null) layoutHudNavCenter.setVisibility(View.VISIBLE);
        if (btnCancelRouteInMap != null) btnCancelRouteInMap.setVisibility(View.VISIBLE);
        if (bigRouteView != null) {
            boolean showPickerOverlay = !isReroute && showPreview;
            bigRouteView.setRoutePreviewMode(showPickerOverlay);
            bigRouteView.setLeftPickerOverlayVisible(showPickerOverlay);
            bigRouteView.setRoutes(routes, idx);
        }

        updateSwitchRouteButtons();

        stopRouteSimulation();
        lastSpokenStepIndex = -1;
        lastSpokenCloseTurn = false;
        if (btnSimulateRoute != null) {
            btnSimulateRoute.setVisibility(View.VISIBLE);
        }
        updateRouteProgressFromCarPosition();
        refreshRemoteSnapshot();
        if (isReroute || !showPreview) prepareVoicePrompts(route);
        if (!isReroute && showPreview) {
            showRoutePreviewPanel(true);
        } else if (!isReroute) {
            showRoutePreviewPanel(false);
            if (bigRouteView != null) {
                bigRouteView.recenterOnCar();
            }
            announceNavigationStart(route);
        }
        if (isReroute) {
            if (voiceNavEnabled && voiceNavigator != null) {
                String msg = "Đã chuyển lộ trình mới.";
                int firstTurnIdx = VoiceNavigator.findNextActionableStepIndex(route.steps, 1);
                if (firstTurnIdx >= 0) {
                    RouteResolver.RouteStep nxt = route.steps.get(firstTurnIdx);
                    double dist = RouteResolver.distanceAlongRouteToStep(
                            nxt, route.polyLats, route.polyLons, 0,
                            lastCarLat, lastCarLon, lastCarLat, lastCarLon, true);
                    RouteResolver.RouteStep fol = (firstTurnIdx + 1 < route.steps.size())
                            ? route.steps.get(firstTurnIdx + 1) : null;
                    msg += " " + VoiceNavigator.buildDecisiveTurnPrompt(
                            nxt, fol, Math.max(dist, nxt.distanceMeters), dist <= 50.0, route.destName);
                    lastSpokenStepIndex = firstTurnIdx;
                    lastSpokenCloseTurn = (dist <= 50.0);
                    lastSpokenVoiceAtMs = android.os.SystemClock.uptimeMillis();
                }
                voiceNavigator.speak(msg);
            }
            Toast.makeText(this,
                    "Đã đổi hướng mới • " + RouteResolver.formatDistance(route.totalDistanceMeters),
                    Toast.LENGTH_SHORT).show();
        } else {
            String bestTag = (idx == 0 && routes.size() > 1) ? " (Tối ưu)" : "";
            Toast.makeText(this,
                    "Tuyến " + (idx + 1) + bestTag + " • "
                            + RouteResolver.formatDistance(route.totalDistanceMeters)
                            + ": " + route.destName,
                    Toast.LENGTH_SHORT).show();
        }
        updateMapChromeButtons();
    }

    private void updateSwitchRouteButtons() {
        int count = candidateRoutes.size();
        int visibility = count > 1 ? View.VISIBLE : View.GONE;
        if (btnSwitchRoute != null) {
            btnSwitchRoute.setVisibility(visibility);
            btnSwitchRoute.setText("Tuyến " + (selectedRouteIndex + 1) + "/" + count);
        }
        if (btnMiniSwitchRoute != null) {
            btnMiniSwitchRoute.setVisibility(visibility);
            btnMiniSwitchRoute.setText((selectedRouteIndex + 1) + "/" + count);
        }
    }

    /** Bộ đọc giọng của máy chạy thêm một tiến trình riêng và phải tải sẵn câu đọc, nên chỉ làm khi thật sự dẫn đường. */
    private void prepareVoicePrompts(RouteResolver.RouteData route) {
        if (!voiceNavEnabled || voiceNavigator == null || route == null) return;
        voiceNavigator.prewarm();
        voiceNavigator.prefetchRoutePrompts(route);
    }

    /** Danh sách đang xem có thêm lựa chọn hoặc thêm tên đường: cập nhật tại chỗ, đường đang chọn không đổi. */
    private void refreshShownRoutes(List<RouteResolver.RouteData> routes) {
        int idx = Math.max(0, Math.min(routes.size() - 1, selectedRouteIndex));
        candidateRoutes = routes;
        selectedRouteIndex = idx;
        activeRoute = routes.get(idx);
        if (bigRouteView != null) bigRouteView.refreshRoutes(routes, idx);
        updateSwitchRouteButtons();
        if (routePreviewVisible) renderRoutePickerPanel();
        if (layoutMapStepsSheet != null && layoutMapStepsSheet.getVisibility() == View.VISIBLE) fillMapStepsList();
        updateRouteProgressFromCarPosition();
        refreshRemoteSnapshot();
    }

    private void showRouteSelectDialog() {
        final List<RouteResolver.RouteData> routes = candidateRoutes;
        if (routes == null || routes.isEmpty()) {
            Toast.makeText(this, "Chưa có tuyến đường để so sánh", Toast.LENGTH_SHORT).show();
            return;
        }
        setRouteExpanded(true);
        showRoutePreviewPanel(true);
    }

    private void selectPreviewRouteCandidate(int index) {
        final List<RouteResolver.RouteData> routes = candidateRoutes;
        if (routes == null || routes.isEmpty()) return;
        int safeIdx = Math.max(0, Math.min(routes.size() - 1, index));
        applyRoutesOnMainThread(routes, safeIdx, false, routePreviewVisible);
    }

    private void startNavigationFromPreview() {
        showRoutePreviewPanel(false);
        if (bigRouteView != null) {
            bigRouteView.setRoutePreviewMode(false);
            bigRouteView.recenterOnCar();
        }
        updateMapChromeButtons();
        updateRouteProgressFromCarPosition();
        prepareVoicePrompts(activeRoute);
        announceNavigationStart(activeRoute);
    }

    private void announceNavigationStart(RouteResolver.RouteData route) {
        if (!voiceNavEnabled || voiceNavigator == null || route == null) return;
        String msg = "Bắt đầu dẫn đường.";
        int firstTurnIdx = VoiceNavigator.findNextActionableStepIndex(route.steps, 1);
        if (firstTurnIdx >= 0) {
            RouteResolver.RouteStep firstTurn = route.steps.get(firstTurnIdx);
            RouteResolver.RouteStep fol = (firstTurnIdx + 1 < route.steps.size())
                    ? route.steps.get(firstTurnIdx + 1) : null;
            double d = RouteResolver.distanceAlongRouteToStep(
                    firstTurn, route.polyLats, route.polyLons, 0,
                    lastCarLat, lastCarLon, lastCarLat, lastCarLon, hasLastGpsFix);
            if (d <= 0.0) d = firstTurn.distanceMeters;
            msg = "Bắt đầu dẫn đường. " + VoiceNavigator.buildDecisiveTurnPrompt(
                    firstTurn, fol, d, d <= 50.0, route.destName);
            lastSpokenStepIndex = firstTurnIdx;
            lastSpokenCloseTurn = (d <= 50.0);
            lastSpokenVoiceAtMs = android.os.SystemClock.uptimeMillis();
        }
        voiceNavigator.speakImmediate(msg);
    }

    private void syncMapSpeedGaugeLayout(boolean gaugeEnabled) {
        if (mapSpeedSignGauge == null) return;
        if (routePreviewVisible) {
            mapSpeedSignGauge.setVisibility(View.GONE);
            return;
        }
        float density = Math.max(1f, getResources().getDisplayMetrics().density);
        int mapWdp = (layoutRouteExpanded != null && layoutRouteExpanded.getWidth() > 0)
                ? Math.round(layoutRouteExpanded.getWidth() / density)
                : ((bigRouteView != null && bigRouteView.getWidth() > 0)
                        ? Math.round(bigRouteView.getWidth() / density)
                        : Math.round(getResources().getDisplayMetrics().widthPixels / density));
        int mapHdp = (layoutRouteExpanded != null && layoutRouteExpanded.getHeight() > 0)
                ? Math.round(layoutRouteExpanded.getHeight() / density)
                : Math.round(getResources().getDisplayMetrics().heightPixels / density);
        boolean crampedH = mapHdp > 0 && mapHdp < 245;
        boolean tightCompactSplit = !isFullscreen && mapWdp > 0 && mapWdp < 440;
        float scale = mapDisplaySettings != null
                ? MapDisplaySettings.clampSpeedIconScale(mapDisplaySettings.speedIconScale)
                : MapDisplaySettings.DEFAULT_SPEED_ICON_SCALE;
        int maxTargetHDp = crampedH ? 36 : (tightCompactSplit ? 46 : (mapWdp > 0 && mapWdp < 510 ? 52 : 64));
        int targetHDp = Math.max(36, Math.min(maxTargetHDp, Math.round(54f * scale)));
        int hPx = CarPlayIcons.dp(this, targetHDp);
        int wPx = Math.round(hPx * (112f / 54f));
        ViewGroup.LayoutParams rawLp = mapSpeedSignGauge.getLayoutParams();
        if (rawLp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) rawLp;
            int topM = CarPlayIcons.dp(this, crampedH ? 0 : 10);
            int leftM = CarPlayIcons.dp(this, crampedH ? 6 : 8);
            if (mlp.width != wPx || mlp.height != hPx || mlp.topMargin != topM || mlp.leftMargin != leftM) {
                mlp.width = wPx;
                mlp.height = hPx;
                mlp.topMargin = topM;
                mlp.leftMargin = leftM;
                mapSpeedSignGauge.setLayoutParams(mlp);
            }
        }
        mapSpeedSignGauge.setVisibility(gaugeEnabled ? View.VISIBLE : View.GONE);
    }

    private void showRoutePreviewPanel(boolean show) {
        routePreviewVisible = show && activeRoute != null;
        if (layoutMapRoutePickerPanel != null) {
            layoutMapRoutePickerPanel.setVisibility(routePreviewVisible ? View.VISIBLE : View.GONE);
        }
        if (bigRouteView != null) {
            bigRouteView.setRoutePreviewMode(routePreviewVisible);
            bigRouteView.setLeftPickerOverlayVisible(routePreviewVisible);
        }
        syncMapSpeedGaugeLayout(inAppSpeedBubbleEnabled);
        if (routePreviewVisible) {
            if (layoutMapTurnCard != null) layoutMapTurnCard.setVisibility(View.GONE);
            if (layoutMapSearchPill != null) layoutMapSearchPill.setVisibility(View.GONE);
            if (layoutMapLeftHudStack != null) layoutMapLeftHudStack.setVisibility(View.GONE);
            if (layoutMapThenPill != null) layoutMapThenPill.setVisibility(View.GONE);
            if (layoutMapBottomCard != null) layoutMapBottomCard.setVisibility(View.GONE);
            if (btnRecenterCar != null) btnRecenterCar.setVisibility(View.GONE);
            if (layoutMapTypePopover != null) layoutMapTypePopover.setVisibility(View.GONE);
            if (layoutMapSearchResults != null) layoutMapSearchResults.setVisibility(View.GONE);
            renderRoutePickerPanel();
        } else {
            if (layoutMapSearchPill != null) layoutMapSearchPill.setVisibility(View.VISIBLE);
            if (layoutMapLeftHudStack != null) layoutMapLeftHudStack.setVisibility(View.VISIBLE);
            if (layoutMapTurnCard != null) {
                layoutMapTurnCard.setVisibility(activeRoute != null ? View.VISIBLE : View.GONE);
            }
            if (layoutMapBottomCard != null) layoutMapBottomCard.setVisibility(View.VISIBLE);
            if (btnRecenterCar != null && bigRouteView != null) {
                btnRecenterCar.setVisibility(!bigRouteView.isFollowCarMode() ? View.VISIBLE : View.GONE);
            }
        }
    }

    private void renderRoutePickerPanel() {
        renderPickerFilterChips();
        List<RouteResolver.RouteData> routes = candidateRoutes;
        if (routes == null || routes.isEmpty()) return;
        int selIdx = Math.max(0, Math.min(routes.size() - 1, selectedRouteIndex));
        RouteResolver.RouteData sel = routes.get(selIdx);

        if (txtPickerOrigin != null) {
            String orig = (sel.originName != null && !sel.originName.isEmpty()) ? sel.originName : "Vị trí của tôi";
            txtPickerOrigin.setText("●  " + orig);
        }
        if (txtPickerDest != null) {
            String dst = (sel.destName != null && !sel.destName.isEmpty()) ? sel.destName : "Điểm đến";
            txtPickerDest.setText("◎  " + dst);
        }
        if (txtPickerRouteCount != null) {
            txtPickerRouteCount.setText(routes.size() + " tuyến gợi ý"
                    + (routeSearchAddingMore ? " • đang tìm thêm…" : ""));
        }
        if (txtPickerOverviewDist != null) {
            txtPickerOverviewDist.setText(RouteResolver.formatDistance(sel.totalDistanceMeters));
        }
        if (txtPickerOverviewTime != null) {
            long etaMs = System.currentTimeMillis() + Math.max(60L, Math.round(sel.totalDurationSec)) * 1000L;
            txtPickerOverviewTime.setText(RouteResolver.formatEta(sel.totalDurationSec) + " • " + fmtClock.format(new Date(etaMs)));
        }
        if (txtPickerOverviewRoads != null) {
            String sum = (sel.roadSummary != null && !sel.roadSummary.isEmpty()) ? sel.roadSummary : "Lộ trình đề xuất";
            String badge = (sel.strategyTag != null && !sel.strategyTag.isEmpty()) ? (" [" + sel.strategyTag + "]") : "";
            txtPickerOverviewRoads.setText("Qua: " + sum + badge);
        }

        if (containerPickerRouteCards == null) return;
        // Trong lúc tìm thêm, danh sách được báo lại nhiều lần: thẻ không đổi thì để yên, kẻo mất cú chạm đang bấm dở.
        StringBuilder cards = new StringBuilder().append(selIdx).append('|').append(cockpitThemeId)
                .append('|').append(mapDarkStyle);
        for (RouteResolver.RouteData rt : routes) {
            cards.append('|').append(rt.strategyTag).append('|').append(rt.providerTag).append('|').append(rt.roadSummary)
                    .append('|').append(rt.hasExpressway).append(rt.hasToll)
                    .append(Math.round(rt.totalDistanceMeters)).append(':').append(Math.round(rt.totalDurationSec));
        }
        if (cards.toString().equals(shownPickerCards) && containerPickerRouteCards.getChildCount() == routes.size()) return;
        shownPickerCards = cards.toString();
        containerPickerRouteCards.removeAllViews();
        int panelW = layoutMapRoutePickerPanel != null ? layoutMapRoutePickerPanel.getWidth() : 0;
        int cardW = (panelW > 0 && panelW < CarPlayIcons.dp(this, 360))
                ? CarPlayIcons.dp(this, 122) : CarPlayIcons.dp(this, 138);
        int padH = CarPlayIcons.dp(this, 8);
        int padV = CarPlayIcons.dp(this, 6);
        int gap = CarPlayIcons.dp(this, 6);
        View selectedCardView = null;

        CockpitThemeEngine.ThemeSpec s = CockpitThemeEngine.getSpec(cockpitThemeId);
        boolean lightHud = s.isLight && !mapDarkStyle;
        int unselBg = lightHud ? 0xFFF1F5F9 : s.subCardBg;
        int unselStroke = lightHud ? 0x200F172A : s.subCardStroke;
        int unselTitle = lightHud ? 0xFF0F172A : 0xFFFFFFFF;
        int unselSub = lightHud ? 0xFF475569 : s.textSecondary;

        for (int i = 0; i < routes.size(); i++) {
            final int routeIdx = i;
            RouteResolver.RouteData rt = routes.get(i);
            boolean isSelected = (i == selIdx);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(padH, padV, padH, padV);
            card.setBackgroundDrawable(isSelected
                    ? CockpitThemeEngine.makeRoundedRect(this, s.accent, 0, 11)
                    : CockpitThemeEngine.makeRoundedRect(this, unselBg, unselStroke, 11));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < routes.size() - 1) lp.rightMargin = gap;
            card.setLayoutParams(lp);
            if (isSelected) selectedCardView = card;

            StringBuilder tagSb = new StringBuilder();
            if (rt.strategyTag != null && !rt.strategyTag.trim().isEmpty()) {
                tagSb.append(rt.strategyTag.trim());
            } else {
                tagSb.append(i == 0 ? "Tối ưu" : ("Phương án " + (i + 1)));
            }
            if (rt.providerTag != null && !rt.providerTag.trim().isEmpty()) {
                tagSb.append(" • ").append(rt.providerTag.trim());
            }
            if (rt.hasExpressway) tagSb.append(" • CT");
            if (rt.hasToll) tagSb.append(" • Thu phí");
            TextView tvTag = new TextView(this);
            tvTag.setText(tagSb.toString());
            tvTag.setTextColor(isSelected ? s.accentInk : (lightHud ? 0xFF0369A1 : 0xFF7DD3FC));
            tvTag.setTextSize(9.5f);
            tvTag.setTypeface(null, android.graphics.Typeface.BOLD);
            tvTag.setSingleLine(true);
            tvTag.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(tvTag);

            TextView tvRoads = new TextView(this);
            String title = (rt.roadSummary != null && !rt.roadSummary.isEmpty())
                    ? rt.roadSummary : ("Tuyến đường " + (i + 1));
            tvRoads.setText((i == 0 ? "★ " : "") + title);
            tvRoads.setTextColor(isSelected ? s.accentInk : unselTitle);
            tvRoads.setTextSize(10.2f);
            tvRoads.setTypeface(null, android.graphics.Typeface.BOLD);
            tvRoads.setMaxLines(2);
            tvRoads.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams roadLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            roadLp.topMargin = CarPlayIcons.dp(this, 2);
            tvRoads.setLayoutParams(roadLp);
            card.addView(tvRoads);

            TextView tvMeta = new TextView(this);
            tvMeta.setText(RouteResolver.formatDistance(rt.totalDistanceMeters)
                    + " • " + RouteResolver.formatEta(rt.totalDurationSec));
            tvMeta.setTextColor(isSelected ? s.accentInk : unselSub);
            tvMeta.setTextSize(9.5f);
            LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            metaLp.topMargin = CarPlayIcons.dp(this, 3);
            tvMeta.setLayoutParams(metaLp);
            card.addView(tvMeta);

            card.setOnClickListener(v -> selectPreviewRouteCandidate(routeIdx));
            containerPickerRouteCards.addView(card);
        }
        final View targetCard = selectedCardView;
        if (targetCard != null && containerPickerRouteCards.getParent() instanceof HorizontalScrollView) {
            final HorizontalScrollView hsv = (HorizontalScrollView) containerPickerRouteCards.getParent();
            hsv.post(() -> {
                int x = Math.max(0, targetCard.getLeft() - CarPlayIcons.dp(MainActivity.this, 8));
                hsv.smoothScrollTo(x, 0);
            });
        }
    }

    private static JSONObject placeToJson(RouteResolver.PlaceResult p) {
        JSONObject o = new JSONObject();
        try {
            o.put("name", p.name != null ? p.name : "");
            o.put("subtitle", p.subtitle != null ? p.subtitle : "");
            o.put("sub", p.subtitle != null ? p.subtitle : "");
            o.put("lat", p.lat);
            o.put("lon", p.lon);
        } catch (Exception ignored) {
        }
        return o;
    }

    private RouteResolver.PlaceResult parsePlaceJson(JSONObject o, String defaultSub) {
        if (o == null) return null;
        String name = o.optString("name", "").trim();
        String sub = o.optString("subtitle", "").trim();
        if (sub.isEmpty()) sub = o.optString("sub", "").trim();
        double lat = o.optDouble("lat", Double.NaN);
        double lon = o.optDouble("lon", Double.NaN);
        if (name.isEmpty() || Double.isNaN(lat) || Double.isNaN(lon)) return null;
        return new RouteResolver.PlaceResult(name, sub.isEmpty() ? defaultSub : sub, lat, lon);
    }

    private RouteResolver.PlaceResult loadSavedPresetPlace(String key) {
        try {
            String raw = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(key, "");
            if (raw == null || raw.trim().isEmpty()) return null;
            return parsePlaceJson(new JSONObject(raw), "");
        } catch (Exception ignored) {
            return null;
        }
    }

    private void savePresetPlace(String key, RouteResolver.PlaceResult place) {
        try {
            SharedPreferences.Editor ed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
            if (place == null || place.name == null || place.name.trim().isEmpty()) {
                ed.remove(key);
            } else {
                ed.putString(key, placeToJson(place).toString());
            }
            ed.apply();
        } catch (Exception ignored) {
        }
    }

    private List<RouteResolver.PlaceResult> loadRecentDestPlaces() {
        List<RouteResolver.PlaceResult> out = new ArrayList<>();
        try {
            String raw = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_RECENT_DESTS, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length() && out.size() < 8; i++) {
                RouteResolver.PlaceResult parsed = parsePlaceJson(arr.optJSONObject(i), "Đã tìm gần đây");
                if (parsed == null) continue;
                if (hasLastGpsFix && RouteResolver.isOutOfReach(lastCarLat, lastCarLon, parsed.lat, parsed.lon)) continue;
                out.add(parsed);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void saveRecentDestPlace(RouteResolver.PlaceResult place) {
        if (place == null || place.name == null || place.name.trim().isEmpty()) return;
        if (Double.isNaN(place.lat) || Double.isNaN(place.lon)) return;
        try {
            List<RouteResolver.PlaceResult> existing = loadRecentDestPlaces();
            JSONArray next = new JSONArray();
            next.put(placeToJson(new RouteResolver.PlaceResult(
                    place.name.trim(), place.subtitle != null ? place.subtitle : "", place.lat, place.lon)));
            String targetName = place.name.trim().toLowerCase(Locale.ROOT);
            for (RouteResolver.PlaceResult old : existing) {
                if (next.length() >= 8) break;
                if (old.name.trim().toLowerCase(Locale.ROOT).equals(targetName)) continue;
                if (RouteResolver.distanceMeters(place.lat, place.lon, old.lat, old.lon) < 250.0) continue;
                next.put(placeToJson(old));
            }
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_RECENT_DESTS, next.toString())
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private String buildRoutePresetsJson() {
        JSONObject root = new JSONObject();
        try {
            root.put("ok", true);
            RouteResolver.PlaceResult home = loadSavedPresetPlace(KEY_SAVED_HOME_PLACE);
            RouteResolver.PlaceResult work = loadSavedPresetPlace(KEY_SAVED_WORK_PLACE);
            root.put("home", home != null ? placeToJson(home) : JSONObject.NULL);
            root.put("work", work != null ? placeToJson(work) : JSONObject.NULL);
            JSONArray recArr = new JSONArray();
            for (RouteResolver.PlaceResult p : loadRecentDestPlaces()) {
                recArr.put(placeToJson(p));
            }
            root.put("recent", recArr);
            JSONArray sugArr = new JSONArray();
            List<RouteResolver.PlaceResult> hubs = RouteResolver.getSuggestedQuickPlaces(
                    lastCarLat, lastCarLon, hasLastGpsFix);
            for (int i = 0; i < hubs.size() && i < 8; i++) {
                sugArr.put(placeToJson(hubs.get(i)));
            }
            root.put("suggested", sugArr);
        } catch (Exception ignored) {
        }
        return root.toString();
    }

    private void handleMapLongPress(final double lat, final double lon) {
        if (isFinishing()) return;
        CarThreads.start("place-name", CarThreads.WAITED_FOR, () -> {
            String resolvedName = "Điểm trên bản đồ (" + String.format(Locale.US, "%.4f, %.4f", lat, lon) + ")";
            try {
                if (offlinePlaceIndex != null) {
                    RouteResolver.PlaceResult near = offlinePlaceIndex.findNearestPlaceBlocking(lat, lon, 1500.0);
                    if (near != null && near.name != null && !near.name.trim().isEmpty()) {
                        resolvedName = "Gần " + near.name.trim();
                    }
                }
                if (resolvedName.startsWith("Điểm trên bản đồ") && offlineVectorTileProvider != null
                        && offlineVectorTileProvider.isAvailable()) {
                    List<OfflineVectorTileProvider.OfflineLabelItem> labels =
                            offlineVectorTileProvider.queryNearbyLabels(lat, lon);
                    OfflineVectorTileProvider.OfflineLabelItem closest = null;
                    double bestM = 800.0;
                    for (OfflineVectorTileProvider.OfflineLabelItem item : labels) {
                        if (item == null || item.text == null || item.text.trim().isEmpty()) continue;
                        double m = RouteResolver.distanceMeters(lat, lon, item.lat, item.lon);
                        if (m < bestM) {
                            bestM = m;
                            closest = item;
                        }
                    }
                    if (closest != null) {
                        resolvedName = "Gần " + closest.text.trim();
                    }
                }
            } catch (Exception ignored) {
            }
            final String targetName = resolvedName;
            mainHandler.post(() -> {
                if (isFinishing()) return;
                String coordsLabel = String.format(Locale.US, "%.5f, %.5f", lat, lon);
                String[] opts = new String[]{
                        "Chỉ đường ngay (Google Maps)",
                        "Xem tuyến gợi ý"
                };
                showDarkChoiceDialog("Ghim vị trí: " + coordsLabel, opts, 0, idx ->
                        launchCarRouteToTarget("", "", lat, lon, targetName, null, idx == 1));
            });
        });
    }

    private void launchCarRouteToTarget(
            final String origQ,
            final String viaQ,
            final double destLat,
            final double destLon,
            final String destName,
            final String destQuery) {
        launchCarRouteToTarget(origQ, viaQ, destLat, destLon, destName, destQuery, true);
    }

    private void launchCarRouteToTarget(
            final String origQ,
            final String viaQ,
            final double destLat,
            final double destLon,
            final String destName,
            final String destQuery,
            final boolean showPreview) {
        if (routeResolver == null) {
            Toast.makeText(this, "Đang khởi tạo bộ định tuyến...", Toast.LENGTH_SHORT).show();
            return;
        }
        routeSessionGen++;
        rerouteInProgress = false;
        // Mở bản đồ ngay và báo đang tìm, đừng để người lái nhìn màn hình cũ mà không biết máy đã nhận lệnh hay chưa.
        setRouteExpanded(true);
        setRouteSearchWaiting(true);
        new RouteSearch(showPreview, true).start(() -> resolveRouteQueryBlocking(
                origQ, viaQ, destLat, destLon, destName, destQuery));
    }

    private static final int ROUTE_GLYPH_BACK = 0;
    private static final int ROUTE_GLYPH_SWAP = 1;
    private static final int ROUTE_GLYPH_HOME = 2;
    private static final int ROUTE_GLYPH_WORK = 3;
    private static final int ROUTE_GLYPH_MORE = 4;
    private static final int ROUTE_GLYPH_CLOCK = 5;
    private static final int ROUTE_GLYPH_PIN = 6;
    private static final int ROUTE_GLYPH_EDIT = 7;

    private static final class RouteSuggestItem {
        final RouteResolver.PlaceResult place;
        final boolean recent;

        RouteSuggestItem(RouteResolver.PlaceResult place, boolean recent) {
            this.place = place;
            this.recent = recent;
        }
    }

    private Drawable createRouteGlyphDrawable(final int kind, final int color, int sizeDp) {
        final int px = CarPlayIcons.dp(this, sizeDp);
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas c) {
                int w = getBounds().width() > 0 ? getBounds().width() : px;
                int h = getBounds().height() > 0 ? getBounds().height() : px;
                float cx = w * 0.5f;
                float cy = h * 0.5f;
                float s = Math.min(w, h) * 0.42f;
                paint.setColor(color);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);

                if (kind == ROUTE_GLYPH_BACK) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(2f, s * 0.28f));
                    Path p = new Path();
                    p.moveTo(cx + s * 0.35f, cy - s * 0.72f);
                    p.lineTo(cx - s * 0.42f, cy);
                    p.lineTo(cx + s * 0.35f, cy + s * 0.72f);
                    c.drawPath(p, paint);
                } else if (kind == ROUTE_GLYPH_SWAP) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1.8f, s * 0.24f));
                    float lx = cx - s * 0.36f;
                    float rx = cx + s * 0.36f;
                    c.drawLine(lx, cy + s * 0.65f, lx, cy - s * 0.65f, paint);
                    c.drawLine(lx - s * 0.28f, cy - s * 0.32f, lx, cy - s * 0.68f, paint);
                    c.drawLine(lx + s * 0.28f, cy - s * 0.32f, lx, cy - s * 0.68f, paint);
                    c.drawLine(rx, cy - s * 0.65f, rx, cy + s * 0.65f, paint);
                    c.drawLine(rx - s * 0.28f, cy + s * 0.32f, rx, cy + s * 0.68f, paint);
                    c.drawLine(rx + s * 0.28f, cy + s * 0.32f, rx, cy + s * 0.68f, paint);
                } else if (kind == ROUTE_GLYPH_HOME) {
                    paint.setStyle(Paint.Style.FILL_AND_STROKE);
                    paint.setStrokeWidth(Math.max(1.5f, s * 0.16f));
                    Path p = new Path();
                    p.moveTo(cx, cy - s * 0.78f);
                    p.lineTo(cx - s * 0.78f, cy - s * 0.05f);
                    p.lineTo(cx - s * 0.56f, cy - s * 0.05f);
                    p.lineTo(cx - s * 0.56f, cy + s * 0.72f);
                    p.lineTo(cx - s * 0.18f, cy + s * 0.72f);
                    p.lineTo(cx - s * 0.18f, cy + s * 0.22f);
                    p.lineTo(cx + s * 0.18f, cy + s * 0.22f);
                    p.lineTo(cx + s * 0.18f, cy + s * 0.72f);
                    p.lineTo(cx + s * 0.56f, cy + s * 0.72f);
                    p.lineTo(cx + s * 0.56f, cy - s * 0.05f);
                    p.lineTo(cx + s * 0.78f, cy - s * 0.05f);
                    p.close();
                    c.drawPath(p, paint);
                } else if (kind == ROUTE_GLYPH_WORK) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1.8f, s * 0.22f));
                    c.drawRect(cx - s * 0.72f, cy - s * 0.35f, cx + s * 0.72f, cy + s * 0.62f, paint);
                    c.drawRect(cx - s * 0.32f, cy - s * 0.68f, cx + s * 0.32f, cy - s * 0.35f, paint);
                    c.drawLine(cx - s * 0.70f, cy + s * 0.08f, cx + s * 0.70f, cy + s * 0.08f, paint);
                } else if (kind == ROUTE_GLYPH_MORE) {
                    paint.setStyle(Paint.Style.FILL);
                    float r = Math.max(1.5f, s * 0.20f);
                    c.drawCircle(cx - s * 0.56f, cy, r, paint);
                    c.drawCircle(cx, cy, r, paint);
                    c.drawCircle(cx + s * 0.56f, cy, r, paint);
                } else if (kind == ROUTE_GLYPH_CLOCK) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1.6f, s * 0.22f));
                    c.drawCircle(cx, cy, s * 0.78f, paint);
                    c.drawLine(cx, cy, cx, cy - s * 0.42f, paint);
                    c.drawLine(cx, cy, cx + s * 0.34f, cy + s * 0.20f, paint);
                } else if (kind == ROUTE_GLYPH_PIN) {
                    paint.setStyle(Paint.Style.FILL);
                    c.drawCircle(cx, cy - s * 0.18f, s * 0.58f, paint);
                    Path tip = new Path();
                    tip.moveTo(cx - s * 0.48f, cy);
                    tip.lineTo(cx, cy + s * 0.85f);
                    tip.lineTo(cx + s * 0.48f, cy);
                    tip.close();
                    c.drawPath(tip, paint);
                    paint.setColor(0xFF141926);
                    c.drawCircle(cx, cy - s * 0.18f, s * 0.22f, paint);
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(Math.max(1.5f, s * 0.22f));
                    c.drawLine(cx - s * 0.55f, cy + s * 0.55f, cx + s * 0.45f, cy - s * 0.45f, paint);
                    c.drawLine(cx - s * 0.55f, cy + s * 0.55f, cx - s * 0.18f, cy + s * 0.50f, paint);
                }
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter cf) {
                paint.setColorFilter(cf);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }

            @Override
            public int getIntrinsicWidth() {
                return px;
            }

            @Override
            public int getIntrinsicHeight() {
                return px;
            }
        };
    }

    private LinearLayout makeRoutePresetSlot(
            int iconKind,
            int iconTint,
            int iconBgColor,
            String title,
            TextView[] outSub,
            ImageView[] outEdit) {
        LinearLayout slot = new LinearLayout(this);
        slot.setOrientation(LinearLayout.HORIZONTAL);
        slot.setGravity(Gravity.CENTER_VERTICAL);
        slot.setPadding(CarPlayIcons.dp(this, 8), CarPlayIcons.dp(this, 7),
                CarPlayIcons.dp(this, 6), CarPlayIcons.dp(this, 7));
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(0xFF192030);
        sbg.setCornerRadius(CarPlayIcons.dp(this, 11));
        sbg.setStroke(CarPlayIcons.dp(this, 1), 0x26FFFFFF);
        slot.setBackgroundDrawable(sbg);

        FrameLayout icoWrap = new FrameLayout(this);
        GradientDrawable cbg = new GradientDrawable();
        cbg.setShape(GradientDrawable.OVAL);
        cbg.setColor(iconBgColor);
        icoWrap.setBackgroundDrawable(cbg);
        int icoSize = CarPlayIcons.dp(this, 28);
        LinearLayout.LayoutParams icoLp = new LinearLayout.LayoutParams(icoSize, icoSize);
        icoWrap.setLayoutParams(icoLp);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(createRouteGlyphDrawable(iconKind, iconTint, 16));
        FrameLayout.LayoutParams ivLp = new FrameLayout.LayoutParams(
                CarPlayIcons.dp(this, 16), CarPlayIcons.dp(this, 16), Gravity.CENTER);
        icoWrap.addView(iv, ivLp);
        slot.addView(icoWrap);

        LinearLayout txtCol = new LinearLayout(this);
        txtCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        txtLp.leftMargin = CarPlayIcons.dp(this, 7);
        txtCol.setLayoutParams(txtLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(0xFFFFFFFF);
        tvTitle.setTextSize(12f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txtCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText("Đặt địa điểm");
        tvSub.setTextColor(0xFF8E99AD);
        tvSub.setTextSize(10.5f);
        tvSub.setSingleLine(true);
        tvSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txtCol.addView(tvSub);
        if (outSub != null && outSub.length > 0) outSub[0] = tvSub;
        slot.addView(txtCol);

        if (outEdit != null && outEdit.length > 0) {
            ImageView ed = new ImageView(this);
            ed.setImageDrawable(createRouteGlyphDrawable(ROUTE_GLYPH_EDIT, 0xFF98A2B3, 13));
            ed.setPadding(CarPlayIcons.dp(this, 5), CarPlayIcons.dp(this, 5),
                    CarPlayIcons.dp(this, 5), CarPlayIcons.dp(this, 5));
            ed.setVisibility(View.GONE);
            outEdit[0] = ed;
            slot.addView(ed);
        }
        return slot;
    }

    private void showCarRoutePlannerDialog() {
        if (isFinishing()) return;
        prepareRouteSearch();
        int pad = CarPlayIcons.dp(this, 12);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundDrawable(TypingDialog.cardBackground(this));

        // Top Google-Maps Location Card (< | blue dot : red pin | Origin + Dest | Swap)
        LinearLayout topCard = new LinearLayout(this);
        topCard.setOrientation(LinearLayout.HORIZONTAL);
        topCard.setGravity(Gravity.CENTER_VERTICAL);
        topCard.setPadding(CarPlayIcons.dp(this, 8), CarPlayIcons.dp(this, 8),
                CarPlayIcons.dp(this, 8), CarPlayIcons.dp(this, 8));
        GradientDrawable topBg = new GradientDrawable();
        topBg.setColor(0xFF181F2F);
        topBg.setCornerRadius(CarPlayIcons.dp(this, 14));
        topBg.setStroke(CarPlayIcons.dp(this, 1), 0x26FFFFFF);
        topCard.setBackgroundDrawable(topBg);
        root.addView(topCard);

        ImageView btnBack = new ImageView(this);
        GradientDrawable backBg = new GradientDrawable();
        backBg.setShape(GradientDrawable.OVAL);
        backBg.setColor(0xFF232B3E);
        btnBack.setBackgroundDrawable(backBg);
        btnBack.setScaleType(ImageView.ScaleType.CENTER);
        btnBack.setImageDrawable(createRouteGlyphDrawable(ROUTE_GLYPH_BACK, 0xFFFFFFFF, 16));
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(
                CarPlayIcons.dp(this, 34), CarPlayIcons.dp(this, 34));
        btnBack.setLayoutParams(backLp);
        topCard.addView(btnBack);

        LinearLayout trackCol = new LinearLayout(this);
        trackCol.setOrientation(LinearLayout.VERTICAL);
        trackCol.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                CarPlayIcons.dp(this, 22), ViewGroup.LayoutParams.WRAP_CONTENT);
        trackLp.leftMargin = CarPlayIcons.dp(this, 4);
        trackCol.setLayoutParams(trackLp);

        View blueDot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(0xFF1A73E8);
        dotBg.setStroke(CarPlayIcons.dp(this, 2), 0xFFFFFFFF);
        blueDot.setBackgroundDrawable(dotBg);
        trackCol.addView(blueDot, new LinearLayout.LayoutParams(
                CarPlayIcons.dp(this, 11), CarPlayIcons.dp(this, 11)));

        TextView tvDots = new TextView(this);
        tvDots.setText("⋮");
        tvDots.setTextColor(0xFF8E8E93);
        tvDots.setTextSize(11f);
        tvDots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dotsLp.topMargin = CarPlayIcons.dp(this, 3);
        dotsLp.bottomMargin = CarPlayIcons.dp(this, 3);
        trackCol.addView(tvDots, dotsLp);

        ImageView pinMarker = new ImageView(this);
        pinMarker.setImageDrawable(createRouteGlyphDrawable(ROUTE_GLYPH_PIN, 0xFFFF453A, 15));
        trackCol.addView(pinMarker, new LinearLayout.LayoutParams(
                CarPlayIcons.dp(this, 15), CarPlayIcons.dp(this, 15)));
        topCard.addView(trackCol);

        LinearLayout inputCol = new LinearLayout(this);
        inputCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams inputColLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputColLp.leftMargin = CarPlayIcons.dp(this, 4);
        inputColLp.rightMargin = CarPlayIcons.dp(this, 6);
        inputCol.setLayoutParams(inputColLp);

        final EditText edOrigin = TypingDialog.makeInput(this, "Vị trí của bạn (GPS xe)");
        ((LinearLayout.LayoutParams) edOrigin.getLayoutParams()).topMargin = 0;
        final EditText edDest = TypingDialog.makeInput(this, "Chọn điểm đến › (gõ không dấu...)");
        inputCol.addView(edOrigin);
        inputCol.addView(edDest);
        topCard.addView(inputCol);

        ImageView btnSwap = new ImageView(this);
        GradientDrawable swapBg = new GradientDrawable();
        swapBg.setShape(GradientDrawable.OVAL);
        swapBg.setColor(0xFF232B3E);
        swapBg.setStroke(CarPlayIcons.dp(this, 1), 0x33FFFFFF);
        btnSwap.setBackgroundDrawable(swapBg);
        btnSwap.setScaleType(ImageView.ScaleType.CENTER);
        btnSwap.setImageDrawable(createRouteGlyphDrawable(ROUTE_GLYPH_SWAP, 0xFFE5E5EA, 17));
        btnSwap.setLayoutParams(new LinearLayout.LayoutParams(
                CarPlayIcons.dp(this, 36), CarPlayIcons.dp(this, 36)));
        topCard.addView(btnSwap);

        // Saved Places Row (Nhà riêng | Nơi làm việc | Điểm qua)
        LinearLayout savedBar = new LinearLayout(this);
        savedBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = CarPlayIcons.dp(this, 8);
        savedBar.setLayoutParams(sbLp);

        final TextView[] tvHomeSubRef = new TextView[1];
        final ImageView[] btnHomeEditRef = new ImageView[1];
        final LinearLayout slotHome = makeRoutePresetSlot(
                ROUTE_GLYPH_HOME, 0xFF64D2FF, 0x260A84FF, "Nhà riêng", tvHomeSubRef, btnHomeEditRef);
        LinearLayout.LayoutParams s1Lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        s1Lp.rightMargin = CarPlayIcons.dp(this, 5);
        slotHome.setLayoutParams(s1Lp);

        final TextView[] tvWorkSubRef = new TextView[1];
        final ImageView[] btnWorkEditRef = new ImageView[1];
        final LinearLayout slotWork = makeRoutePresetSlot(
                ROUTE_GLYPH_WORK, 0xFF30D158, 0x2630D158, "Nơi làm việc", tvWorkSubRef, btnWorkEditRef);
        LinearLayout.LayoutParams s2Lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        s2Lp.rightMargin = CarPlayIcons.dp(this, 5);
        slotWork.setLayoutParams(s2Lp);

        final TextView[] tvViaSubRef = new TextView[1];
        final LinearLayout slotVia = makeRoutePresetSlot(
                ROUTE_GLYPH_MORE, 0xFFD1D5DB, 0x26FFFFFF, "Điểm qua", tvViaSubRef, null);
        tvViaSubRef[0].setText("Thêm đường");
        final View viaText = (View) tvViaSubRef[0].getParent();
        LinearLayout.LayoutParams s3Lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
        slotVia.setLayoutParams(s3Lp);

        savedBar.addView(slotHome);
        savedBar.addView(slotWork);
        savedBar.addView(slotVia);
        root.addView(savedBar);

        final EditText edVia = TypingDialog.makeInput(this, "Điểm muốn đi qua / Cầu / Đường (tùy chọn)");
        edVia.setVisibility(View.GONE);
        root.addView(edVia);

        HorizontalScrollView scrollPlannerFilters = new HorizontalScrollView(this);
        scrollPlannerFilters.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams filterScrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        filterScrollLp.topMargin = CarPlayIcons.dp(this, 6);
        scrollPlannerFilters.setLayoutParams(filterScrollLp);
        final LinearLayout plannerFilterRow = new LinearLayout(this);
        plannerFilterRow.setOrientation(LinearLayout.HORIZONTAL);
        scrollPlannerFilters.addView(plannerFilterRow);
        populateRouteFilterChips(plannerFilterRow, true, new Runnable() {
            @Override
            public void run() {
                populateRouteFilterChips(plannerFilterRow, true, this);
            }
        });
        root.addView(scrollPlannerFilters);

        // Build unified initial "Gần đây" + fallback hubs list
        final List<RouteSuggestItem> initialItems = new ArrayList<>();
        List<RouteResolver.PlaceResult> recentPlaces = loadRecentDestPlaces();
        for (RouteResolver.PlaceResult rp : recentPlaces) {
            initialItems.add(new RouteSuggestItem(rp, true));
        }
        List<RouteResolver.PlaceResult> quickPlaces = RouteResolver.getSuggestedQuickPlaces(
                lastCarLat, lastCarLon, hasLastGpsFix);
        for (RouteResolver.PlaceResult qp : quickPlaces) {
            boolean dup = false;
            for (RouteSuggestItem ex : initialItems) {
                if (RouteResolver.distanceMeters(ex.place.lat, ex.place.lon, qp.lat, qp.lon) < 300.0) {
                    dup = true;
                    break;
                }
            }
            if (!dup) initialItems.add(new RouteSuggestItem(qp, false));
            if (initialItems.size() >= 12) break;
        }

        // Divider + "Gần đây" header
        View divider = new View(this);
        divider.setBackgroundColor(0x1FFFFFFF);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, CarPlayIcons.dp(this, 1));
        divLp.topMargin = CarPlayIcons.dp(this, 8);
        root.addView(divider, divLp);

        LinearLayout hdrRow = new LinearLayout(this);
        hdrRow.setOrientation(LinearLayout.HORIZONTAL);
        hdrRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.topMargin = CarPlayIcons.dp(this, 6);
        hdrLp.bottomMargin = CarPlayIcons.dp(this, 4);
        hdrRow.setLayoutParams(hdrLp);

        final TextView tvSuggestHint = new TextView(this);
        tvSuggestHint.setText(recentPlaces.isEmpty() ? "Gợi ý điểm đến" : "Gần đây");
        tvSuggestHint.setTextColor(0xFFFFFFFF);
        tvSuggestHint.setTextSize(12.5f);
        tvSuggestHint.setTypeface(tvSuggestHint.getTypeface(), android.graphics.Typeface.BOLD);
        tvSuggestHint.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdrRow.addView(tvSuggestHint);

        final TextView btnCancelAssign = new TextView(this);
        btnCancelAssign.setText("Hủy đặt");
        btnCancelAssign.setTextColor(0xFFFF9F0A);
        btnCancelAssign.setTextSize(11.5f);
        btnCancelAssign.setTypeface(btnCancelAssign.getTypeface(), android.graphics.Typeface.BOLD);
        btnCancelAssign.setPadding(CarPlayIcons.dp(this, 8), CarPlayIcons.dp(this, 2),
                CarPlayIcons.dp(this, 4), CarPlayIcons.dp(this, 2));
        btnCancelAssign.setVisibility(View.GONE);
        hdrRow.addView(btnCancelAssign);
        root.addView(hdrRow);

        final List<RouteSuggestItem> suggestItems = new ArrayList<>(initialItems);
        final ArrayAdapter<RouteSuggestItem> suggestAdapter =
                new ArrayAdapter<RouteSuggestItem>(this, 0, suggestItems) {
                    @Override
                    public View getView(int position, View convertView, ViewGroup parent) {
                        LinearLayout row;
                        ImageView ivIcon;
                        TextView tvName;
                        TextView tvSub;
                        if (convertView instanceof LinearLayout && convertView.getTag() instanceof Object[]) {
                            row = (LinearLayout) convertView;
                            Object[] tags = (Object[]) convertView.getTag();
                            ivIcon = (ImageView) tags[0];
                            tvName = (TextView) tags[1];
                            tvSub = (TextView) tags[2];
                        } else {
                            row = new LinearLayout(MainActivity.this);
                            row.setOrientation(LinearLayout.HORIZONTAL);
                            row.setGravity(Gravity.CENTER_VERTICAL);
                            row.setPadding(CarPlayIcons.dp(MainActivity.this, 10),
                                    CarPlayIcons.dp(MainActivity.this, 7),
                                    CarPlayIcons.dp(MainActivity.this, 10),
                                    CarPlayIcons.dp(MainActivity.this, 7));

                            ivIcon = new ImageView(MainActivity.this);
                            ivIcon.setScaleType(ImageView.ScaleType.CENTER);
                            int iconBox = CarPlayIcons.dp(MainActivity.this, 30);
                            row.addView(ivIcon, new LinearLayout.LayoutParams(iconBox, iconBox));

                            LinearLayout col = new LinearLayout(MainActivity.this);
                            col.setOrientation(LinearLayout.VERTICAL);
                            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                            colLp.leftMargin = CarPlayIcons.dp(MainActivity.this, 10);
                            col.setLayoutParams(colLp);

                            tvName = new TextView(MainActivity.this);
                            tvName.setTextColor(0xFFFFFFFF);
                            tvName.setTextSize(13f);
                            tvName.setTypeface(tvName.getTypeface(), android.graphics.Typeface.BOLD);
                            tvName.setSingleLine(true);
                            tvName.setEllipsize(android.text.TextUtils.TruncateAt.END);

                            tvSub = new TextView(MainActivity.this);
                            tvSub.setTextColor(0xFF98A2B3);
                            tvSub.setTextSize(11f);
                            tvSub.setSingleLine(true);
                            tvSub.setEllipsize(android.text.TextUtils.TruncateAt.END);

                            col.addView(tvName);
                            col.addView(tvSub);
                            row.addView(col);
                            row.setTag(new Object[]{ivIcon, tvName, tvSub});
                        }
                        RouteSuggestItem rowItem = getItem(position);
                        if (rowItem != null && rowItem.place != null) {
                            RouteResolver.PlaceResult item = rowItem.place;
                            GradientDrawable rBg = new GradientDrawable();
                            rBg.setShape(GradientDrawable.OVAL);
                            rBg.setColor(rowItem.recent ? 0xFF21283B : 0x260A84FF);
                            ivIcon.setBackgroundDrawable(rBg);
                            ivIcon.setImageDrawable(createRouteGlyphDrawable(
                                    rowItem.recent ? ROUTE_GLYPH_CLOCK : ROUTE_GLYPH_PIN,
                                    rowItem.recent ? 0xFFCBD5E1 : 0xFF64D2FF,
                                    15));

                            tvName.setText(item.name);
                            String subTxt = item.subtitle != null ? item.subtitle : "";
                            if (hasLastGpsFix) {
                                double dM = RouteResolver.distanceMeters(lastCarLat, lastCarLon, item.lat, item.lon);
                                String distTag = "~" + RouteResolver.formatDistance(dM);
                                subTxt = subTxt.isEmpty() ? distTag : (subTxt + " • " + distTag);
                            }
                            tvSub.setText(subTxt);
                        }
                        return row;
                    }
                };

        final ListView lvDestSuggest = new ListView(this);
        lvDestSuggest.setAdapter(suggestAdapter);
        lvDestSuggest.setDivider(new android.graphics.drawable.ColorDrawable(0x1AFFFFFF));
        lvDestSuggest.setDividerHeight(CarPlayIcons.dp(this, 1));
        GradientDrawable listBg = new GradientDrawable();
        listBg.setColor(0xFF161B29);
        listBg.setCornerRadius(CarPlayIcons.dp(this, 12));
        listBg.setStroke(CarPlayIcons.dp(this, 1), 0x22FFFFFF);
        lvDestSuggest.setBackgroundDrawable(listBg);
        root.addView(lvDestSuggest, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = CarPlayIcons.dp(this, 8);
        btnRow.setLayoutParams(brLp);

        TextView tvFooterNote = new TextView(this);
        tvFooterNote.setText("Gõ không dấu để gợi ý nhanh");
        tvFooterNote.setTextColor(0xFF8E8E93);
        tvFooterNote.setTextSize(11f);
        tvFooterNote.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnRow.addView(tvFooterNote);

        Button btnCancel = new Button(this);
        btnCancel.setText("Đóng");
        btnCancel.setTextColor(0xFFE5E5EA);
        btnCancel.setBackgroundResource(R.drawable.bg_carplay_btn_secondary);
        btnCancel.setPadding(CarPlayIcons.dp(this, 12), 0, CarPlayIcons.dp(this, 12), 0);
        btnCancel.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, CarPlayIcons.dp(this, 34)));

        Button btnGoogleMaps = new Button(this);
        btnGoogleMaps.setAllCaps(false);
        btnGoogleMaps.setText("Mở Google Maps");
        btnGoogleMaps.setTextColor(0xFF64D2FF);
        btnGoogleMaps.setBackgroundResource(R.drawable.bg_carplay_btn_secondary);
        btnGoogleMaps.setPadding(CarPlayIcons.dp(this, 12), 0, CarPlayIcons.dp(this, 12), 0);
        LinearLayout.LayoutParams gmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, CarPlayIcons.dp(this, 34));
        gmLp.leftMargin = CarPlayIcons.dp(this, 8);
        btnGoogleMaps.setLayoutParams(gmLp);

        Button btnGo = new Button(this);
        btnGo.setAllCaps(false);
        btnGo.setText("Tìm nhiều tuyến gợi ý");
        btnGo.setTextColor(0xFFFFFFFF);
        btnGo.setBackgroundResource(R.drawable.bg_carplay_btn_blue);
        btnGo.setPadding(CarPlayIcons.dp(this, 14), 0, CarPlayIcons.dp(this, 14), 0);
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, CarPlayIcons.dp(this, 34));
        goLp.leftMargin = CarPlayIcons.dp(this, 8);
        btnGo.setLayoutParams(goLp);

        btnRow.addView(btnCancel);
        btnRow.addView(btnGoogleMaps);
        btnRow.addView(btnGo);
        root.addView(btnRow);

        final TypingDialog dialog = new TypingDialog(this, root, true);
        final boolean[] dialogClosed = new boolean[]{false};
        final int[] suggestSeq = new int[]{0};
        final Runnable[] pendingSuggest = new Runnable[1];
        final String[] assignSlot = new String[]{""};
        final RouteResolver.PlaceResult[] savedHome = new RouteResolver.PlaceResult[]{
                loadSavedPresetPlace(KEY_SAVED_HOME_PLACE)
        };
        final RouteResolver.PlaceResult[] savedWork = new RouteResolver.PlaceResult[]{
                loadSavedPresetPlace(KEY_SAVED_WORK_PLACE)
        };

        final Runnable refreshPresetUi = () -> {
            tvHomeSubRef[0].setText(savedHome[0] != null ? savedHome[0].name : "Đặt địa điểm");
            tvHomeSubRef[0].setTextColor(savedHome[0] != null ? 0xFF64D2FF : 0xFF8E99AD);
            btnHomeEditRef[0].setVisibility(savedHome[0] != null ? View.VISIBLE : View.GONE);

            tvWorkSubRef[0].setText(savedWork[0] != null ? savedWork[0].name : "Đặt địa điểm");
            tvWorkSubRef[0].setTextColor(savedWork[0] != null ? 0xFF30D158 : 0xFF8E99AD);
            btnWorkEditRef[0].setVisibility(savedWork[0] != null ? View.VISIBLE : View.GONE);

            String viaTxt = edVia.getText().toString().trim();
            tvViaSubRef[0].setText(viaTxt.isEmpty() ? "Thêm đường" : viaTxt);
        };
        refreshPresetUi.run();

        final Runnable exitAssignMode = () -> {
            assignSlot[0] = "";
            btnCancelAssign.setVisibility(View.GONE);
            String curQ = edDest.getText().toString().trim();
            if (curQ.isEmpty()) {
                tvSuggestHint.setText(recentPlaces.isEmpty() ? "Gợi ý điểm đến" : "Gần đây");
            } else {
                tvSuggestHint.setText("Gợi ý cho \"" + curQ + "\"");
            }
            tvSuggestHint.setTextColor(0xFFFFFFFF);
        };

        btnCancelAssign.setOnClickListener(v -> exitAssignMode.run());

        LinearLayout[] presetSlots = new LinearLayout[]{slotHome, slotWork};
        ImageView[] presetEdits = new ImageView[]{btnHomeEditRef[0], btnWorkEditRef[0]};
        final String[] slotKeys = new String[]{"home", "work"};
        final String[] slotLabels = new String[]{"Nhà riêng", "Nơi làm việc"};
        for (int idx = 0; idx < 2; idx++) {
            final int sIdx = idx;
            final RouteResolver.PlaceResult[] slotRef = (idx == 0) ? savedHome : savedWork;
            final Runnable startAssign = () -> {
                assignSlot[0] = slotKeys[sIdx];
                tvSuggestHint.setText("Chọn địa điểm để lưu làm " + slotLabels[sIdx] + ":");
                tvSuggestHint.setTextColor(0xFF64D2FF);
                btnCancelAssign.setVisibility(View.VISIBLE);
                dialog.typeInto(edDest);
            };
            presetSlots[idx].setOnClickListener(v -> {
                if (slotRef[0] != null) {
                    dialog.dismiss();
                    launchCarRouteToTarget(
                            edOrigin.getText().toString().trim(),
                            edVia.getText().toString().trim(),
                            slotRef[0].lat, slotRef[0].lon, slotRef[0].name, slotRef[0].name);
                } else {
                    startAssign.run();
                }
            });
            presetSlots[idx].setOnLongClickListener(v -> {
                startAssign.run();
                return true;
            });
            presetEdits[idx].setOnClickListener(v -> startAssign.run());
        }

        slotVia.setOnClickListener(v -> {
            boolean show = edVia.getVisibility() != View.VISIBLE;
            edVia.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) dialog.typeInto(edVia);
            else if (dialog.isKeyboardShown()) dialog.typeInto(edDest);
        });
        edVia.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshPresetUi.run();
            }
        });

        btnSwap.setOnClickListener(v -> {
            String o = edOrigin.getText().toString();
            String d = edDest.getText().toString();
            edOrigin.setText(d);
            edDest.setText(o);
            edDest.setSelection(edDest.getText().length());
        });

        lvDestSuggest.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= suggestItems.size()) return;
            RouteResolver.PlaceResult picked = suggestItems.get(position).place;
            if (!assignSlot[0].isEmpty()) {
                boolean isHome = "home".equals(assignSlot[0]);
                savePresetPlace(isHome ? KEY_SAVED_HOME_PLACE : KEY_SAVED_WORK_PLACE, picked);
                if (isHome) savedHome[0] = picked;
                else savedWork[0] = picked;
                refreshPresetUi.run();
                edDest.setText("");
                exitAssignMode.run();
                Toast.makeText(MainActivity.this,
                        "Đã lưu " + (isHome ? "Nhà riêng" : "Nơi làm việc") + ": " + picked.name,
                        Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            launchCarRouteToTarget(
                    edOrigin.getText().toString().trim(),
                    edVia.getText().toString().trim(),
                    picked.lat,
                    picked.lon,
                    picked.name,
                    picked.name);
        });

        edDest.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (pendingSuggest[0] != null) {
                    mainHandler.removeCallbacks(pendingSuggest[0]);
                }
                final String q = s.toString().trim();
                final int seq = ++suggestSeq[0];
                if (q.isEmpty()) {
                    suggestItems.clear();
                    suggestItems.addAll(initialItems);
                    suggestAdapter.notifyDataSetChanged();
                    if (assignSlot[0].isEmpty()) {
                        tvSuggestHint.setText(recentPlaces.isEmpty() ? "Gợi ý điểm đến" : "Gần đây");
                    }
                    return;
                }
                if (q.length() < 2) {
                    if (assignSlot[0].isEmpty()) {
                        tvSuggestHint.setText("Gõ thêm để hiện gợi ý không dấu...");
                    }
                    return;
                }
                if (assignSlot[0].isEmpty()) {
                    tvSuggestHint.setText("Đang tìm gợi ý cho \"" + q + "\"...");
                }
                Runnable task = () -> CarThreads.start("place-search", CarThreads.WAITED_FOR, () -> {
                    if (routeResolver == null) return;
                    try {
                        routeResolver.suggestPlaces(q, lastCarLat, lastCarLon, hasLastGpsFix, (found, complete) -> {
                            if (found.isEmpty() && !complete) return;
                            mainHandler.post(() -> {
                                if (dialogClosed[0] || isFinishing() || seq != suggestSeq[0]) return;
                                suggestItems.clear();
                                for (RouteResolver.PlaceResult f : found) {
                                    suggestItems.add(new RouteSuggestItem(f, false));
                                }
                                if (assignSlot[0].isEmpty()) {
                                    tvSuggestHint.setText(!found.isEmpty()
                                            ? "Tìm thấy " + found.size() + " gợi ý (chạm để chọn):"
                                            : "Chưa thấy gợi ý, bấm \""
                                                    + (dialog.isKeyboardShown() ? "Đường" : "Tìm nhiều tuyến gợi ý")
                                                    + "\" để tìm thẳng");
                                }
                                suggestAdapter.notifyDataSetChanged();
                            });
                        });
                    } catch (Exception ignored) {
                    }
                });
                pendingSuggest[0] = task;
                mainHandler.postDelayed(task, 240L);
            }
        });

        dialog.setOnDismissListener(d -> {
            dialogClosed[0] = true;
            if (pendingSuggest[0] != null) {
                mainHandler.removeCallbacks(pendingSuggest[0]);
            }
            enableImmersiveMode();
        });
        btnBack.setOnClickListener(v -> dialog.dismiss());
        btnCancel.setOnClickListener(v -> dialog.dismiss());
        Runnable submitAction = () -> {
            final String origQ = edOrigin.getText().toString().trim();
            final String viaQ = edVia.getText().toString().trim();
            final String destQ = edDest.getText().toString().trim();
            if (destQ.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập hoặc chọn điểm đến", Toast.LENGTH_SHORT).show();
                dialog.typeInto(edDest);
                return;
            }
            dialog.dismiss();
            launchCarRouteToTarget(origQ, viaQ, Double.NaN, Double.NaN, "", destQ);
        };
        btnGo.setOnClickListener(v -> submitAction.run());
        btnGoogleMaps.setOnClickListener(v -> {
            final String destQ = edDest.getText().toString().trim();
            if (destQ.isEmpty()) {
                RouteResolver.RouteData curRt = getSelectedOrActiveRoute();
                if (curRt != null) {
                    dialog.dismiss();
                    openGoogleMapsExternal(curRt.destLat, curRt.destLon, curRt.destName);
                } else {
                    Toast.makeText(this, "Vui lòng nhập hoặc chọn điểm đến", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            if (routeResolver == null) {
                Toast.makeText(this, "Đang khởi tạo bộ định tuyến...", Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            CarThreads.start("place-search", CarThreads.WAITED_FOR, () -> {
                try {
                    List<RouteResolver.PlaceResult> found = routeResolver.searchPlacesBlocking(
                            destQ, lastCarLat, lastCarLon, hasLastGpsFix);
                    mainHandler.post(() -> {
                        if (isFinishing()) return;
                        if (found != null && !found.isEmpty()) {
                            RouteResolver.PlaceResult best = found.get(0);
                            openGoogleMapsExternal(best.lat, best.lon, best.name);
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "Không tìm thấy tọa độ cho \"" + destQ + "\"", Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> Toast.makeText(MainActivity.this,
                            "Không tìm được điểm đến trên Google Maps", Toast.LENGTH_SHORT).show());
                }
            });
        });
        dialog.addInput(edOrigin, OneSideKeyboardHelper.Purpose.map("Nhập điểm đi (trống = vị trí xe)..."), submitAction);
        dialog.addInput(edDest, OneSideKeyboardHelper.Purpose.MAP, submitAction);
        dialog.addInput(edVia, OneSideKeyboardHelper.Purpose.map("Nhập điểm muốn đi qua..."), submitAction);
        dialog.setKeyboardListener(typing -> {
            // Bên cạnh bàn phím chỉ còn nửa màn hình: phím "Đường" và nút quay lại đã thay cho hàng nút dưới cùng,
            // nhường chỗ cho danh sách gợi ý.
            btnRow.setVisibility(typing ? View.GONE : View.VISIBLE);
            viaText.setVisibility(typing ? View.GONE : View.VISIBLE);
            LinearLayout.LayoutParams viaLp = (LinearLayout.LayoutParams) slotVia.getLayoutParams();
            viaLp.width = typing ? ViewGroup.LayoutParams.WRAP_CONTENT : 0;
            viaLp.weight = typing ? 0f : 0.85f;
            slotVia.setLayoutParams(viaLp);
        });
        dialog.typeInto(edDest);
        dialog.show();
    }

    private void updateRouteProgressFromCarPosition() {
        int activeSpeed = simulatingRoute ? simSpeedKmh : latestSpeedKmh;
        RouteResolver.RouteData route = activeRoute;
        if (route == null) {
            if (hasLastGpsFix) {
                maybeRefreshRoadAndSpeedLimitAsync(lastCarLat, lastCarLon, false);
            }
            if (isRouteExpanded && bigRouteView != null) {
                bigRouteView.updateCarPosition(
                        lastCarLat, lastCarLon, lastCarBearing, 0, hasLastGpsFix, activeSpeed, -1.0, -1.0);
            }
            return;
        }

        double refLat = simulatingRoute ? simLat : (hasLastGpsFix ? lastCarLat : route.originLat);
        double refLon = simulatingRoute ? simLon : (hasLastGpsFix ? lastCarLon : route.originLon);
        float bearing = simulatingRoute ? simBearing : lastCarBearing;
        boolean hasFix = simulatingRoute || hasLastGpsFix;

        double[] lats = route.polyLats;
        double[] lons = route.polyLons;
        RouteResolver.PolylineProjection proj =
                RouteResolver.projectOntoRoute(route, refLat, refLon, lastRouteProjSegIdx);
        int nearestPolyIdx = proj.segIndex;
        lastRouteProjSegIdx = nearestPolyIdx;
        double minDistToPolyM = proj.distanceMeters;
        double projRemMeters = proj.remainingAlongRouteMeters;

        if (!simulatingRoute && hasFix) {
            if (route.hasVia && !viaStopCompleted
                    && RouteResolver.distanceMeters(refLat, refLon, route.viaLat, route.viaLon) <= 130.0) {
                viaStopCompleted = true;
            }
            float acc = (gpsStabilizer.accuracyMeters > 0f && gpsStabilizer.accuracyMeters < 80f)
                    ? gpsStabilizer.accuracyMeters : 20f;
            double offThresholdM = mapDisplaySettings.getOffRouteThresholdMeters(acc);
            if (!hasEnteredActiveRoute && (minDistToPolyM <= 60.0
                    || (!routePreviewVisible && (RouteResolver.distanceMeters(refLat, refLon, route.originLat, route.originLon) > 90.0
                    || (activeSpeed >= 6 && minDistToPolyM > offThresholdM))))) {
                hasEnteredActiveRoute = true;
            }
            // Đang xem trước thì để người lái tự chọn, máy không tự nhảy sang đường khác.
            if (minDistToPolyM > 40.0 && !routePreviewVisible && candidateRoutes.size() > 1) {
                for (int altIdx = 0; altIdx < candidateRoutes.size(); altIdx++) {
                    if (altIdx == selectedRouteIndex) continue;
                    RouteResolver.RouteData alt = candidateRoutes.get(altIdx);
                    if (alt == null || alt.polyLats == null || alt.polyLons == null) continue;
                    if (alt.geometry().distanceMetersTo(refLat, refLon) <= 28.0) {
                        applyRoutesOnMainThread(candidateRoutes, altIdx, true);
                        return;
                    }
                }
            }
            float angleDiff = RouteResolver.angularDiffDeg(bearing, proj.segBearingDeg);
            double effectiveThresholdM = RouteResolver.computeEffectiveOffRouteThresholdMeters(
                    offThresholdM, activeSpeed, angleDiff);
            double distToDestM = RouteResolver.distanceMeters(refLat, refLon, route.destLat, route.destLon);

            if (hasEnteredActiveRoute && !routePreviewVisible && minDistToPolyM > effectiveThresholdM) {
                long nowUptime = android.os.SystemClock.uptimeMillis();
                if (offRouteConsecutiveFixes == 0) {
                    offRouteFirstMs = nowUptime;
                    offRouteStartLat = refLat;
                    offRouteStartLon = refLon;
                    // Có thể sắp phải tính lại đường: mở kết nối trước để lúc cần khỏi chờ bắt tay.
                    if (routeResolver != null) routeResolver.openRouteServersAsync();
                }
                offRouteConsecutiveFixes++;
                double movedAwayM = RouteResolver.distanceMeters(offRouteStartLat, offRouteStartLon, refLat, refLon);
                long cooldownMs = lastRerouteFailed ? 2800L : 4000L;
                if (RouteResolver.shouldTriggerAutoReroute(
                        hasEnteredActiveRoute,
                        routePreviewVisible,
                        minDistToPolyM,
                        effectiveThresholdM,
                        offThresholdM,
                        movedAwayM,
                        nowUptime - offRouteFirstMs,
                        offRouteConsecutiveFixes,
                        activeSpeed,
                        nowUptime - lastRerouteAtMs,
                        cooldownMs,
                        Math.max(projRemMeters, distToDestM),
                        rerouteInProgress)) {
                    double rerouteBearing = activeSpeed >= 6 ? bearing : Double.NaN;
                    triggerAutoReroute(refLat, refLon, rerouteBearing, route, nearestPolyIdx, minDistToPolyM, routeSessionGen);
                }
            } else if (minDistToPolyM <= effectiveThresholdM * 0.85) {
                offRouteConsecutiveFixes = 0;
            }
        }
        boolean onRoute = simulatingRoute || (hasFix && minDistToPolyM <= 85.0);

        if (!onRoute) {
            activeStepIndex = 0;
            hasLastTurn = false;
            if (!route.steps.isEmpty() && (!hasFix || bearing == 0f)) {
                RouteResolver.RouteStep first = route.steps.get(0);
                bearing = RouteResolver.bearingDeg(route.originLat, route.originLon, first.lat, first.lon);
            }
        } else if (!route.steps.isEmpty()) {
            int safeStep = Math.max(0, Math.min(route.steps.size() - 1, activeStepIndex));
            int nextStepIdx = RouteResolver.pickActiveStepIndex(
                    route.steps, lats, lons, proj.segIndex, proj.projLat, proj.projLon, refLat, refLon, safeStep);
            if (nextStepIdx > safeStep) {
                RouteResolver.RouteStep completed = route.steps.get(nextStepIdx - 1);
                if (!"depart".equalsIgnoreCase(completed.maneuverType)) {
                    lastTurnLat = completed.lat;
                    lastTurnLon = completed.lon;
                    hasLastTurn = true;
                }
            }
            activeStepIndex = nextStepIdx;
            if (!hasFix || bearing == 0f) {
                if (lats != null && lats.length >= 2) {
                    bearing = RouteResolver.polylineBearingAheadDeg(lats, lons, proj.segIndex, 28.0);
                } else {
                    RouteResolver.RouteStep nextSt = route.steps.get(Math.min(activeStepIndex, route.steps.size() - 1));
                    bearing = RouteResolver.bearingDeg(refLat, refLon, nextSt.lat, nextSt.lon);
                }
            }
        }

        double distSinceLastTurnM = -1.0;
        if (onRoute && hasLastTurn) {
            distSinceLastTurnM = RouteResolver.distanceMeters(refLat, refLon, lastTurnLat, lastTurnLon);
            if (distSinceLastTurnM > 75.0) {
                hasLastTurn = false;
                distSinceLastTurnM = -1.0;
            }
        }

        String arrowTxt = "↑";
        activeBigTurnIconId = GoogleMapIcons.ICON_TURN_STRAIGHT;
        String roadName = route.destName;
        String stepDistTxt = "";
        double dToStep = -1.0;
        if (!route.steps.isEmpty()) {
            RouteResolver.RouteStep cur = route.steps.get(Math.max(0, Math.min(route.steps.size() - 1, activeStepIndex)));
            arrowTxt = RouteResolver.maneuverArrow(cur.maneuverType, cur.modifier);
            activeBigTurnIconId = GoogleMapIcons.maneuverToIconId(cur.maneuverType, cur.modifier);
            roadName = cur.instructionVi;
            dToStep = RouteResolver.distanceAlongRouteToStep(
                    cur, lats, lons, proj.segIndex, proj.projLat, proj.projLon, refLat, refLon, onRoute);
            stepDistTxt = RouteResolver.formatDistance(dToStep);
            if (onRoute && !routePreviewVisible) {
                maybeSpeakTurnPrompt(activeStepIndex, cur, dToStep);
            }
        }
        double approachDist = (onRoute && dToStep >= 0.0) ? dToStep : -1.0;
        double exitedTurnDist = (onRoute && distSinceLastTurnM >= 0.0 && distSinceLastTurnM <= 55.0) ? distSinceLastTurnM : -1.0;
        if (bigRouteView != null) {
            bigRouteView.updateCarPosition(
                    refLat, refLon, bearing, activeStepIndex, hasFix, activeSpeed, approachDist, exitedTurnDist);
        }
        String turnLine = stepDistTxt.isEmpty()
                ? (arrowTxt + " " + roadName)
                : (arrowTxt + " " + stepDistTxt + " • " + roadName);

        double remMeters = route.totalDistanceMeters;
        if (onRoute && lats != null) {
            if (simulatingRoute && lats.length > 1) {
                int remIdx = Math.max(0, Math.min(lats.length - 1, simPolyIdx));
                remMeters = Math.min(route.totalDistanceMeters,
                        RouteResolver.distanceMeters(refLat, refLon, lats[remIdx], lons[remIdx])
                                + route.geometry().remainingM[remIdx]);
            } else {
                remMeters = Math.min(route.totalDistanceMeters, projRemMeters);
            }
        }
        long remSec = Math.round(route.totalDurationSec);
        if (onRoute && route.totalDistanceMeters > 50.0) {
            remSec = Math.max(15L, Math.round(route.totalDurationSec * (remMeters / route.totalDistanceMeters)));
        }
        String etaClock = fmtClock.format(new Date(System.currentTimeMillis() + remSec * 1000L));
        String etaDurTxt = RouteResolver.formatEta(remSec);
        String remDistTxt = RouteResolver.formatDistance(remMeters);
        String summaryTxt = etaDurTxt;
        String subSummaryTxt = remDistTxt + " · " + etaClock;

        maybeRefreshRoadAndSpeedLimitAsync(refLat, refLon, false);
        if (layoutMapThenPill != null && txtMapThenText != null) {
            int nextIdx = activeStepIndex + 1;
            if (!routePreviewVisible && mapDisplaySettings.showNextTurnCallout
                    && route.steps != null && nextIdx >= 0 && nextIdx < route.steps.size()) {
                RouteResolver.RouteStep afterNext = route.steps.get(nextIdx);
                int thenIconId = GoogleMapIcons.maneuverToIconId(afterNext.maneuverType, afterNext.modifier);
                setTextIfChanged(txtMapThenText,
                        "Sau đó (" + RouteResolver.formatDistance(afterNext.distanceMeters) + ")");
                if (styleChanged(txtMapThenText, thenIconId)) {
                    txtMapThenText.setCompoundDrawablePadding(CarPlayIcons.dp(this, 5));
                    txtMapThenText.setCompoundDrawablesWithIntrinsicBounds(
                            null, null,
                            GoogleMapIcons.createInlineDrawable(this, thenIconId, 13, 0xFFE6F4EA),
                            null);
                }
                layoutMapThenPill.setVisibility(View.VISIBLE);
            } else {
                layoutMapThenPill.setVisibility(View.GONE);
            }
        }
        if (btnMapStepsToggle != null) {
            btnMapStepsToggle.setVisibility(View.VISIBLE);
        }
        if (progressMapRouteBar != null) {
            if (mapDisplaySettings.showRouteProgressBar && route.totalDistanceMeters > 10.0) {
                int prog = (int) Math.max(0, Math.min(1000,
                        Math.round(1000.0 * (1.0 - (remMeters / route.totalDistanceMeters)))));
                progressMapRouteBar.setProgress(prog);
                progressMapRouteBar.setVisibility(View.VISIBLE);
            } else {
                progressMapRouteBar.setVisibility(View.GONE);
            }
        }

        setTextIfChanged(txtMiniTurn, turnLine);
        setTextIfChanged(txtMiniRouteSummary,
                RouteResolver.formatDistance(remMeters) + " • " + RouteResolver.formatEta(remSec));
        if (txtBigTurnArrow != null && styleChanged(txtBigTurnArrow, activeBigTurnIconId)) {
            txtBigTurnArrow.setText("");
            txtBigTurnArrow.setBackgroundDrawable(GoogleMapIcons.createCenteredButtonBg(
                    this, activeBigTurnIconId, 22, 0xFFFFFFFF, 0f, 0x26FFFFFF, 0x40FFFFFF, 9));
        }
        setTickingText(txtBigTurnDist, stepDistTxt.isEmpty() ? "Đích đến" : stepDistTxt);
        setTextIfChanged(txtBigTurn, roadName);
        if (txtBigRouteSummary != null) {
            txtBigRouteSummary.setVisibility(View.VISIBLE);
            setTextIfChanged(txtBigRouteSummary, summaryTxt);
            if (styleChanged(txtBigRouteSummary, GoogleMapIcons.ICON_ECO_LEAF)) {
                txtBigRouteSummary.setCompoundDrawablePadding(CarPlayIcons.dp(this, 3));
                txtBigRouteSummary.setCompoundDrawablesWithIntrinsicBounds(
                        null, null,
                        GoogleMapIcons.createInlineDrawable(this, GoogleMapIcons.ICON_ECO_LEAF, 11, 0xFF4ADE80),
                        null);
            }
        }
        if (rerouteInProgress) {
            setTextIfChanged(txtBigRouteNextDist, "Đi lệch tuyến · Đang tính lại...");
        } else if (!onRoute && hasFix) {
            setTextIfChanged(txtBigRouteNextDist, "Cách tuyến " + RouteResolver.formatDistance(minDistToPolyM));
        } else if (mapDisplaySettings.showDestCard) {
            setTextIfChanged(txtBigRouteNextDist, subSummaryTxt + " · " + route.destName
                    + (simulatingRoute ? " (Thử)" : ""));
        } else {
            setTextIfChanged(txtBigRouteNextDist, subSummaryTxt + (simulatingRoute ? " · Thử" : ""));
        }
        updateCurrentRoadBannerUi();
    }

    private void resetOffRouteTracking(boolean enteredRoute) {
        hasEnteredActiveRoute = enteredRoute;
        offRouteConsecutiveFixes = 0;
        offRouteFirstMs = 0L;
        lastRouteProjSegIdx = -1;
    }

    private void triggerAutoReroute(
            final double carLat,
            final double carLon,
            final double carBearingDeg,
            final RouteResolver.RouteData deviatedRoute,
            final int fromPolyIdx,
            final double distOffRouteM,
            final int expectedGen) {
        if (rerouteInProgress || deviatedRoute == null || routeResolver == null) return;
        rerouteInProgress = true;
        long nowUptime = android.os.SystemClock.uptimeMillis();
        lastRerouteAtMs = nowUptime;
        offRouteConsecutiveFixes = 0;
        final boolean keepVia = deviatedRoute.hasVia && !viaStopCompleted;

        if (voiceNavEnabled && voiceNavigator != null && (nowUptime - lastRerouteVoiceMs) >= 15000L) {
            lastRerouteVoiceMs = nowUptime;
            voiceNavigator.speakImmediate("Đang tính lại đường mới.");
        }
        if (txtBigRouteNextDist != null) {
            String target = (deviatedRoute.destName != null && !deviatedRoute.destName.isEmpty())
                    ? deviatedRoute.destName : "điểm đến";
            txtBigRouteNextDist.setText("Đang điều chỉnh đường tới " + target + "...");
        }
        final RouteResolver.RouteQuery query = RouteResolver.RouteQuery.reroute(
                carLat, carLon, carBearingDeg, deviatedRoute, keepVia, mapDisplaySettings.toRouteOptions());
        CarThreads.start("route-find", CarThreads.WAITED_FOR, () -> {
            try {
                routeResolver.findReroute(
                        query, deviatedRoute, fromPolyIdx, distOffRouteM, new RerouteResult(expectedGen));
                mainHandler.post(() -> {
                    if (expectedGen == routeSessionGen) rerouteInProgress = false; // kể cả khi bị lần tìm khác thay thế
                });
            } catch (Exception noNewRoute) {
                mainHandler.post(() -> {
                    if (isFinishing() || expectedGen != routeSessionGen) return;
                    rerouteInProgress = false;
                    lastRerouteFailed = true;
                    updateRouteProgressFromCarPosition();
                });
            }
        });
    }

    /** Đường mới sau khi xe đi chệch: lần báo đầu thì chuyển sang ngay, các lần sau chỉ điền thêm tên đường. */
    private final class RerouteResult implements RouteResolver.RouteListener {
        private final int sessionGen;
        private List<RouteResolver.RouteData> shown;
        private volatile boolean dropped;

        RerouteResult(int sessionGen) {
            this.sessionGen = sessionGen;
        }

        @Override
        public boolean onRoutes(final List<RouteResolver.RouteData> routes, boolean complete) {
            mainHandler.post(() -> show(routes));
            return !dropped;
        }

        private void show(List<RouteResolver.RouteData> routes) {
            if (dropped || isFinishing() || activeRoute == null || sessionGen != routeSessionGen
                    || (shown != null && candidateRoutes != shown)) {
                dropped = true;
                return;
            }
            boolean first = shown == null;
            shown = routes;
            if (!first) {
                refreshShownRoutes(routes);
                return;
            }
            rerouteInProgress = false;
            lastRerouteFailed = false;
            candidateRoutes = routes;
            selectedRouteIndex = 0;
            applyRoutesOnMainThread(routes, 0, true);
            surfaceRouteNoticeIfPresent();
        }
    }

    private void landOnMusicAfterMapCollapse() {
        hideYtSuggestPanel();
        if (hasActiveTrackLoaded() || isAnyPlaying()) {
            returnToAudioStageOnChannelBack = false;
            if (layoutSearchResults != null) {
                layoutSearchResults.setVisibility(View.GONE);
            }
            if (layoutIdleWelcome != null) {
                layoutIdleWelcome.setVisibility(View.GONE);
            }
            updateAudioStageUi();
            updateYouTubeGridColumnsDeferred();
            updateYouTubeTopBarReturnHomeUi();
            updateDockHighlights();
        } else {
            returnToYouTubeHub(YT_NAV_HOME);
        }
    }

    private void setRouteExpanded(boolean expand) {
        if (dualAppMode && !expand) {
            exitDualAppMode(false, rightPanelVisible, true);
            return;
        }
        boolean wasExpanded = isRouteExpanded;
        isRouteExpanded = expand;
        if (isShowingAppGrid && expand) {
            showAppGridPage(false);
        }
        if (expand) {
            if (playerView != null) playerView.hideController();
            if (playerViewTexture != null) playerViewTexture.hideController();
        }
        if (expand && activeRoute == null) {
            seedLastKnownLocation();
            if (bigRouteView != null) {
                bigRouteView.setRoute(null);
                bigRouteView.updateCarPosition(lastCarLat, lastCarLon, lastCarBearing, 0, hasLastGpsFix);
            }
            activeBigTurnIconId = GoogleMapIcons.ICON_TURN_STRAIGHT;
            if (txtBigTurnArrow != null) txtBigTurnArrow.setText("");
            setTickingText(txtBigTurnDist, mapDarkStyle ? "Bản Đồ Đêm" : "Bản Đồ");
            if (txtBigTurn != null) {
                txtBigTurn.setText(hasLastGpsFix ? "Đang theo vị trí GPS đầu xe" : "Chạm Chọn đường để dẫn hướng");
            }
            if (txtBigRouteSummary != null) {
                txtBigRouteSummary.setText(hasLastGpsFix ? "Bản đồ tự do" : "Chưa có lộ trình");
            }
            if (txtBigRouteNextDist != null) {
                txtBigRouteNextDist.setText("");
                txtBigRouteNextDist.setVisibility(View.GONE);
            }
        }
        if (btnSimulateRoute != null) {
            btnSimulateRoute.setVisibility(activeRoute != null ? View.VISIBLE : View.GONE);
        }
        if (btnCancelRouteInMap != null) {
            btnCancelRouteInMap.setVisibility(activeRoute != null ? View.VISIBLE : View.GONE);
        }
        if (btnMapStepsToggle != null) {
            btnMapStepsToggle.setVisibility(activeRoute != null ? View.VISIBLE : View.GONE);
        }
        if (activeRoute == null) {
            if (layoutMapThenPill != null) layoutMapThenPill.setVisibility(View.GONE);
            if (progressMapRouteBar != null) progressMapRouteBar.setVisibility(View.GONE);
            if (layoutMapStepsSheet != null) layoutMapStepsSheet.setVisibility(View.GONE);
        }
        if (!expand) {
            if (layoutMapTypePopover != null) layoutMapTypePopover.setVisibility(View.GONE);
            if (layoutMapStepsSheet != null) layoutMapStepsSheet.setVisibility(View.GONE);
            if (layoutMapSearchResults != null) layoutMapSearchResults.setVisibility(View.GONE);
        }
        updateMapChromeButtons();
        if (expand) {
            maybeRefreshRoadAndSpeedLimitAsync(lastCarLat, lastCarLon, true);
            updateCurrentRoadBannerUi();
            updateMapSpeedLimitStripUi();
        }
        syncDashboardDualLayout(false);
        if (expand && layoutRouteExpanded != null) {
            layoutRouteExpanded.post(this::updateAdaptiveMapHudLayout);
        }
        if (layoutMediaTopBar != null) {
            layoutMediaTopBar.setVisibility((isFullscreen && (expand || dualAppMode)) ? View.GONE : View.VISIBLE);
        }
        if (!expand && wasExpanded && !dualAppMode) {
            landOnMusicAfterMapCollapse();
        } else {
            updateAudioStageUi();
            updateYouTubeTopBarReturnHomeUi();
            updateDockHighlights();
        }
        if (mapSpeedSignGauge != null) {
            syncMapSpeedGaugeLayout(inAppSpeedBubbleEnabled);
            mapSpeedSignGauge.setTelemetry(getDisplaySpeedKmh(), activeSpeedLimitKmh, mapDarkStyle);
        }
        if (speedBubbleView != null) {
            speedBubbleView.setVisibility(View.GONE);
        }
        syncSearchBarMode(expand);
    }

    private void clearActiveRoute() {
        clearActiveRoute(false);
    }

    private void clearActiveRoute(boolean keepMapOpen) {
        routeSessionGen++;
        rerouteInProgress = false;
        viaStopCompleted = false;
        resetOffRouteTracking(false);
        stopRouteSimulation();
        speedLimitStabilityFilter.reset();
        resetTrafficVoiceAlertState();
        routeSearchIds.incrementAndGet();
        routeSearchAddingMore = false;
        setRouteSearchWaiting(false);
        candidateRoutes = Collections.emptyList();
        selectedRouteIndex = 0;
        activeRoute = null;
        activeStepIndex = 0;
        activeBigTurnIconId = GoogleMapIcons.ICON_TURN_STRAIGHT;
        hasLastTurn = false;
        lastSpokenStepIndex = -1;
        if (btnSwitchRoute != null) btnSwitchRoute.setVisibility(View.GONE);
        if (btnMiniSwitchRoute != null) btnMiniSwitchRoute.setVisibility(View.GONE);
        if (btnSimulateRoute != null) btnSimulateRoute.setVisibility(View.GONE);
        if (btnCancelRouteInMap != null) btnCancelRouteInMap.setVisibility(View.GONE);
        showRoutePreviewPanel(false);
        if (layoutHudNavCenter != null) layoutHudNavCenter.setVisibility(View.GONE);
        if (keepMapOpen || dualAppMode) {
            setRouteExpanded(true);
            Toast.makeText(this, "Đã huỷ lộ trình • Đã về bản đồ tự do", Toast.LENGTH_SHORT).show();
        } else {
            isRouteExpanded = false;
            syncDashboardDualLayout(false);
            syncSearchBarMode(false);
        }
        refreshRemoteSnapshot();
    }

    private void adjustVolume(int direction) {
        if (audioManager == null) return;
        try {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI);
        } catch (Exception ignored) {
        }
    }

    private final Runnable remoteSheetRefreshTask = new Runnable() {
        @Override
        public void run() {
            if (layoutRemoteSheet != null && layoutRemoteSheet.getVisibility() == View.VISIBLE) {
                renderRemoteSheetContent(false);
                mainHandler.postDelayed(this, 2000L);
            }
        }
    };

    private String getActiveWifiSsidLabel() {
        try {
            if (wifiManager != null) {
                WifiInfo info = wifiManager.getConnectionInfo();
                if (info != null) {
                    String ssid = info.getSSID();
                    if (ssid != null) {
                        ssid = ssid.trim();
                        if (ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() >= 2) {
                            ssid = ssid.substring(1, ssid.length() - 1);
                        }
                        if (!ssid.isEmpty() && !"<unknown ssid>".equalsIgnoreCase(ssid)
                                && !"0x".equalsIgnoreCase(ssid)) {
                            return ssid;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private void updateSheetModeTabStyles() {
        RemoteSheetHelper.applySegmentedTabStyle(btnSheetModeWifi, activeRemoteMode == 0);
        RemoteSheetHelper.applySegmentedTabStyle(btnSheetModeHotspot, activeRemoteMode == 1);
    }

    private void showQrInSheet(String qrPayload, String emptyMessage) {
        if (qrPayload == null || qrPayload.isEmpty()) {
            if (imgSheetQr != null) {
                imgSheetQr.setImageDrawable(null);
                imgSheetQr.setVisibility(View.GONE);
            }
            if (txtSheetQrEmpty != null) {
                txtSheetQrEmpty.setText(emptyMessage);
                txtSheetQrEmpty.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (txtSheetQrEmpty != null) txtSheetQrEmpty.setVisibility(View.GONE);
        if (imgSheetQr != null) {
            imgSheetQr.setVisibility(View.VISIBLE);
            if (!qrPayload.equals(lastRenderedQrUrl) || lastRenderedQrBitmap == null) {
                int qrPx = Math.max(360, CarPlayIcons.dp(this, 168));
                Bitmap bmp = QrCodeGenerator.createQrBitmap(qrPayload, qrPx);
                if (bmp != null) {
                    lastRenderedQrUrl = qrPayload;
                    lastRenderedQrBitmap = bmp;
                    imgSheetQr.setImageBitmap(bmp);
                }
            } else if (imgSheetQr.getDrawable() == null) {
                imgSheetQr.setImageBitmap(lastRenderedQrBitmap);
            }
        }
    }

    private void renderRemoteSheetContent(boolean forceRescan) {
        updateSheetModeTabStyles();
        List<RemoteServer.EndpointInfo> endpoints = forceRescan
                ? RemoteServer.scanEndpointsInternal()
                : RemoteServer.getCachedEndpoints();
        int port = remoteServer != null ? remoteServer.getPort() : 8080;
        Button btnOpenWifi = findViewById(R.id.btnSheetOpenWifi);
        RemoteSheetHelper.applyActionCapsuleStyle(btnOpenWifi, true);
        if (btnSheetRefreshIp != null) {
            btnSheetRefreshIp.setBackgroundResource(R.drawable.bg_ios_action_secondary);
            btnSheetRefreshIp.setTextColor(0xFF64D2FF);
        }
        if (btnSheetMirrorApp != null) {
            btnSheetMirrorApp.setVisibility(isAnyMirrorAppInstalled(getPackageManager()) ? View.VISIBLE : View.GONE);
        }

        if (activeRemoteMode == 1) {
            // Chế độ 1: Đầu xe tự phát Wi-Fi (0 cần mạng cho cả xe và iPhone)
            boolean apOn = carHotspotHelper != null && carHotspotHelper.isHotspotActive();
            String ssid = carHotspotHelper != null ? carHotspotHelper.getActiveSsid() : "CarPlay_Xe";
            String pass = carHotspotHelper != null ? carHotspotHelper.getActivePassword() : "";
            String wifiQr = CarHotspotHelper.buildWifiQrPayload(ssid, pass);
            String apUrl = RemoteServer.pickHotspotUrl(endpoints, port);

            if (dotSheetRemote != null) {
                dotSheetRemote.setBackgroundResource(apOn ? R.drawable.bg_dot_green : R.drawable.bg_dot_amber);
            }
            if (txtSheetNetworkStatus != null) {
                txtSheetNetworkStatus.setText(apOn
                        ? ("ĐANG PHÁT WI-FI • " + ssid)
                        : "PHÁT WI-FI TỪ XE (0 CẦN MẠNG)");
            }
            if (txtSheetUrls != null) {
                txtSheetUrls.setText(hotspotShowWebQr
                        ? apUrl
                        : ("Wi-Fi: " + ssid + (!pass.isEmpty() ? "  •  MK: " + pass : " (Không MK)")));
            }
            if (txtSheetPortHint != null) {
                txtSheetPortHint.setText(hotspotShowWebQr
                        ? ("Wi-Fi: " + ssid + " • Quét QR bên phải để mở Safari")
                        : ("Safari: " + apUrl + " • Xong Bước 1 bấm QR 2: Mở Safari"));
            }
            if (txtSheetGuide != null) {
                txtSheetGuide.setText(
                        "1. Bấm 'Bật Phát Wi-Fi Xe' (hoặc 'Hotspot HT' + 'Sửa Wi-Fi').\n"
                        + "2. Mở Camera iPhone quét QR 1/2 để tự vào Wi-Fi đầu xe.\n"
                        + "3. Bấm 'QR 2: Mở Safari >' ở trên rồi quét lại bằng Camera để mở ngay (Thêm vào Màn hình chính để lần sau 1 chạm).");
            }
            if (btnSheetSwitchIp != null) {
                btnSheetSwitchIp.setVisibility(View.VISIBLE);
                btnSheetSwitchIp.setText(hotspotShowWebQr ? "< QR 1: Vào Wi-Fi" : "QR 2: Mở Safari >");
            }
            if (btnSheetEditHotspot != null) {
                btnSheetEditHotspot.setVisibility(View.VISIBLE);
            }
            if (btnSheetModeAction != null) {
                btnSheetModeAction.setVisibility(View.VISIBLE);
                btnSheetModeAction.setText(apOn ? "Tắt Wi-Fi Xe" : "Bật Phát Wi-Fi Xe");
            }
            if (btnOpenWifi != null) btnOpenWifi.setText("Hotspot HT");
            if (txtSheetQrCaption != null) {
                txtSheetQrCaption.setText(hotspotShowWebQr
                        ? "QR 2/2: Quét mở Safari"
                        : "QR 1/2: Quét vào Wi-Fi xe");
            }
            showQrInSheet(hotspotShowWebQr ? apUrl : wifiQr,
                    "Chạm 'Bật Phát Wi-Fi Xe' hoặc 'Sửa Wi-Fi'");
            return;
        }

        // Chế độ 0: iPhone Điểm phát cá nhân / Wi-Fi LAN (Khuyên dùng)
        if (btnSheetModeAction != null) btnSheetModeAction.setVisibility(View.GONE);
        if (btnSheetEditHotspot != null) btnSheetEditHotspot.setVisibility(View.GONE);
        if (btnOpenWifi != null) btnOpenWifi.setText("Mở Wi-Fi");
        if (txtSheetQrCaption != null) txtSheetQrCaption.setText("Quét QR bằng Camera iPhone");

        String ssid = getActiveWifiSsidLabel();
        if (endpoints.isEmpty()) {
            if (dotSheetRemote != null) dotSheetRemote.setBackgroundResource(R.drawable.bg_dot_amber);
            if (txtSheetNetworkStatus != null) {
                txtSheetNetworkStatus.setText(ssid.isEmpty()
                        ? "CHƯA NỐI ĐIỂM PHÁT IPHONE / WI-FI"
                        : ("Wi-Fi: " + ssid + " (Đang lấy IP...)"));
            }
            if (txtSheetUrls != null) {
                txtSheetUrls.setText("Nối Wi-Fi xe vào Điểm phát iPhone hoặc chuyển tab bên");
            }
            if (txtSheetPortHint != null) {
                txtSheetPortHint.setText("Nếu bố không bật Hotspot trên iPhone → chọn tab 'Đầu xe tự phát Wi-Fi'");
            }
            if (txtSheetGuide != null) {
                txtSheetGuide.setText(
                        "• Cách 1 (Nghe YouTube + dẫn đường): Bật Điểm truy cập cá nhân trên iPhone → nối Wi-Fi xe vào (lần sau xe tự nhớ) rồi bấm 'Làm mới'.\n"
                        + "• Cách 2 (0 cần bật Hotspot iPhone): Chọn tab 'Đầu xe tự phát Wi-Fi' ở trên.");
            }
            if (btnSheetSwitchIp != null) btnSheetSwitchIp.setVisibility(View.GONE);
            showQrInSheet("", "Chưa kết nối Wi-Fi.\nHãy nối Điểm phát iPhone hoặc dùng tab 'Đầu xe tự phát Wi-Fi'.");
            return;
        }

        if (selectedRemoteIpIndex < 0 || selectedRemoteIpIndex >= endpoints.size()) {
            selectedRemoteIpIndex = 0;
        }
        RemoteServer.EndpointInfo ep = endpoints.get(selectedRemoteIpIndex);
        String chosenUrl = "http://" + ep.ip + ":" + port;

        if (dotSheetRemote != null) dotSheetRemote.setBackgroundResource(R.drawable.bg_dot_green);
        if (txtSheetNetworkStatus != null) {
            String netLabel = !ssid.isEmpty() ? ("Wi-Fi: " + ssid) : ep.label;
            txtSheetNetworkStatus.setText(netLabel + " • Sẵn sàng cho iPhone");
        }
        if (txtSheetUrls != null) {
            txtSheetUrls.setText(chosenUrl);
        }
        if (txtSheetPortHint != null) {
            txtSheetPortHint.setText(RemoteSheetHelper.formatCompactEndpointHint(ep.label, ep.ip, port));
        }
        if (txtSheetGuide != null) {
            txtSheetGuide.setText(
                    "1. Mở Camera mặc định trên iPhone quét mã QR bên phải để mở Safari ngay.\n"
                    + "2. Bấm Chia sẻ → Thêm vào Màn hình chính để lần sau bố bấm 1 chạm là mở.");
        }
        if (btnSheetSwitchIp != null) {
            if (endpoints.size() > 1) {
                btnSheetSwitchIp.setVisibility(View.VISIBLE);
                btnSheetSwitchIp.setText("Đổi IP (" + (selectedRemoteIpIndex + 1) + "/" + endpoints.size() + ")");
            } else {
                btnSheetSwitchIp.setVisibility(View.GONE);
            }
        }
        showQrInSheet(chosenUrl, "Chưa có mã QR");
    }

    private void showRemoteSheet() {
        hideKeyboard();
        renderRemoteSheetContent(true);
        layoutRemoteSheet.setVisibility(View.VISIBLE);
        mainHandler.removeCallbacks(remoteSheetRefreshTask);
        mainHandler.postDelayed(remoteSheetRefreshTask, 2000L);
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private void hideRemoteSheet() {
        mainHandler.removeCallbacks(remoteSheetRefreshTask);
        layoutRemoteSheet.setVisibility(View.GONE);
        updateYouTubeTopBarReturnHomeUi();
        updateDockHighlights();
    }

    private static final String[] MIRROR_APP_PACKAGES = new String[]{
            "cn.manstep.phonemirrorBox",
            "com.zjinnova.zlink",
            "com.tlink.carplay",
            "net.easyconn",
            "com.carbit.carlink"
    };

    private boolean isAnyMirrorAppInstalled(PackageManager pm) {
        for (String pkg : MIRROR_APP_PACKAGES) {
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                return true;
            }
        }
        return false;
    }

    private void launchInstalledMirrorApp() {
        PackageManager pm = getPackageManager();
        for (String pkg : MIRROR_APP_PACKAGES) {
            Intent intent = pm.getLaunchIntentForPackage(pkg);
            if (intent != null) {
                try {
                    startActivity(intent);
                    return;
                } catch (Exception ignored) {
                }
            }
        }
        Toast.makeText(this, "Không tìm thấy AutoKit / Zlink / EasyConnection trên đầu xe", Toast.LENGTH_LONG).show();
    }

    private GestureDetector gridSwipeDetector;
    private boolean gridSwipeConsumed = false;

    private void setupCarPlayGrid() {
        gridSwipeDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                gridSwipeConsumed = false;
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) return false;
                float dx = e2.getX() - e1.getX();
                float dy = e2.getY() - e1.getY();
                if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > CarPlayIcons.dp(MainActivity.this, 42)) {
                    gridSwipeConsumed = true;
                    if (dx < 0 && currentGridPage + 1 < totalGridPages) {
                        setGridPage(currentGridPage + 1, 1);
                    } else if (dx > 0 && currentGridPage > 0) {
                        setGridPage(currentGridPage - 1, -1);
                    }
                    return true;
                }
                return false;
            }
        });

        carPlayGridStage.setOnTouchListener((v, event) -> {
            gridSwipeDetector.onTouchEvent(event);
            return true;
        });

        btnPagePrev.setOnClickListener(v -> {
            if (currentGridPage > 0) setGridPage(currentGridPage - 1, -1);
        });
        btnPageNext.setOnClickListener(v -> {
            if (currentGridPage + 1 < totalGridPages) setGridPage(currentGridPage + 1, 1);
        });
        if (btnGridReorder != null) {
            btnGridReorder.setOnClickListener(v -> setGridReorderMode(!gridReorderMode));
        }
        if (btnGridResetOrder != null) {
            btnGridResetOrder.setOnClickListener(v -> resetGridTileOrderToDefault());
        }
        updateGridReorderUi();
    }

    private boolean gridAppsRequested = false;

    /** Đọc tên và biểu tượng mọi app trên xe khá nặng nên chỉ làm khi máy rảnh hoặc khi mở lưới ứng dụng. */
    private void startLoadingGridApps() {
        if (gridAppsRequested) return;
        gridAppsRequested = true;
        final PackageManager pm = getPackageManager();
        CarThreads.start("grid-apps", CarThreads.CAN_WAIT, () -> {
            final List<CarPlayTile> built = new ArrayList<>();
            built.add(new CarPlayTile("Lịch", CarPlayIcons.ICON_CALENDAR, null, null,
                    this::showAppleCalendarDialog, DockCustomizer.KEY_CALENDAR));
            built.add(new CarPlayTile("Bluetooth", CarPlayIcons.ICON_BLUETOOTH, null, null,
                    this::showBluetoothManagerDialog, DockCustomizer.KEY_BLUETOOTH));
            built.add(new CarPlayTile("YouTube & Nhạc", CarPlayIcons.ICON_NOW_PLAYING, null, null,
                    () -> executeDockKey(DockCustomizer.KEY_MUSIC), DockCustomizer.KEY_MUSIC));
            built.add(new CarPlayTile("Nhạc & Video xe", CarPlayIcons.ICON_LOCAL_MEDIA, null, null,
                    this::openLocalMediaBrowser, DockCustomizer.KEY_LOCAL));
            built.add(new CarPlayTile("Tốc độ nổi", CarPlayIcons.ICON_SPEED_BUBBLE, null, null,
                    this::showSpeedBubbleDialog, DockCustomizer.KEY_SPEED));
            built.add(new CarPlayTile("Hình nền", CarPlayIcons.ICON_WALLPAPER, null, null,
                    () -> showWallpaperPickerPage(true, true), DockCustomizer.KEY_WALLPAPER));
            built.add(new CarPlayTile("Cài đặt", CarPlayIcons.ICON_SETTINGS, null, null, () ->
                    openCarSettingsModal(SettingsModalHelper.TAB_WIDGETS), DockCustomizer.KEY_SETTINGS));
            built.add(new CarPlayTile("Thanh tác vụ", CarPlayIcons.ICON_DOCK_CUSTOM, null, null,
                    this::openDockCustomizeDialog, "builtin:dock_custom"));
            built.add(new CarPlayTile("Toyota", CarPlayIcons.ICON_HOME, null, null,
                    this::openOriginalCarHomeScreen, DockCustomizer.KEY_HOME));
            if (isAnyMirrorAppInstalled(pm)) {
                built.add(new CarPlayTile("CarPlay USB", CarPlayIcons.ICON_AUTOKIT, null, null,
                        this::launchInstalledMirrorApp, "builtin:autokit"));
            }

            Intent query = new Intent(Intent.ACTION_MAIN, null);
            query.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);
            List<CarPlayTile> installed = new ArrayList<>();
            String myPkg = getPackageName();
            for (ResolveInfo ri : resolved) {
                String pkg = ri.activityInfo.packageName;
                if (myPkg.equals(pkg)) continue;
                CharSequence labelCs = ri.loadLabel(pm);
                String label = labelCs != null ? labelCs.toString() : pkg;
                installed.add(new CarPlayTile(label, 0, pkg, ri, null, DockCustomizer.PKG_PREFIX + pkg));
            }
            Collections.sort(installed, (a, b) -> a.label.compareToIgnoreCase(b.label));
            built.addAll(installed);

            final List<String> savedKeys = AppGridOrderHelper.parseOrderKeys(
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                            .getString(AppGridOrderHelper.KEY_GRID_ORDER, ""));
            final List<CarPlayTile> ordered = AppGridOrderHelper.applySavedOrder(built, savedKeys);

            mainHandler.post(() -> {
                if (isFinishing()) return;
                defaultOrderGridTiles.clear();
                defaultOrderGridTiles.addAll(built);
                gridTiles.clear();
                gridTiles.addAll(ordered);
                totalGridPages = Math.max(1, (gridTiles.size() + GRID_PAGE_SIZE - 1) / GRID_PAGE_SIZE);
                if (isShowingAppGrid) {
                    setGridPage(0, 0);
                } else {
                    updateGridPaginationUi();
                }
            });
            // Lấy biểu tượng của app khác phải mở gói cài đặt của nó: làm sẵn ở đây để lật trang không bị khựng.
            for (CarPlayTile tile : ordered) {
                if (tile.resolveInfo == null) continue;
                try {
                    tile.appIcon = tile.resolveInfo.loadIcon(pm);
                } catch (Throwable unreadable) {
                    // lúc hiện sẽ thử lại
                }
            }
        });
    }

    private int getEffectiveGridIconDp() {
        int stageH = (carPlayGridStage != null && carPlayGridStage.getHeight() > 0)
                ? carPlayGridStage.getHeight()
                : Math.max(0, getResources().getDisplayMetrics().heightPixels - CarPlayIcons.dp(this, 68));
        float density = getResources().getDisplayMetrics().density;
        return AppGridOrderHelper.computeEffectiveGridIconDp(preferredGridIconDp, stageH, density, GRID_ROWS);
    }

    private Drawable resolveTileIcon(CarPlayTile tile, int iconDp) {
        if (tile.cachedIcon != null) {
            return tile.cachedIcon;
        }
        if (tile.iconType > 0) {
            tile.cachedIcon = CarPlayIcons.createSquircleIcon(this, tile.iconType, iconDp);
        } else if (tile.resolveInfo != null) {
            Drawable icon = tile.appIcon;
            if (icon == null) icon = tile.resolveInfo.loadIcon(getPackageManager());
            tile.cachedIcon = CarPlayIcons.frameAndroidAppIcon(this, icon, iconDp);
        }
        return tile.cachedIcon;
    }

    private void setGridReorderMode(boolean active) {
        gridReorderMode = active;
        gridSelectedSwapIndex = -1;
        updateGridReorderUi();
        if (isShowingAppGrid && !gridTiles.isEmpty()) {
            setGridPage(currentGridPage, 0);
        }
    }

    private void updateGridReorderUi() {
        if (btnGridReorder != null) {
            btnGridReorder.setText(gridReorderMode ? "Xong ✓" : "Sắp xếp");
            btnGridReorder.setTextColor(gridReorderMode ? 0xFF34D399 : 0xFF38BDF8);
        }
        if (btnGridResetOrder != null) {
            btnGridResetOrder.setVisibility(gridReorderMode ? View.VISIBLE : View.GONE);
        }
        if (txtGridReorderBanner != null) {
            if (!gridReorderMode) {
                txtGridReorderBanner.setVisibility(View.GONE);
            } else {
                txtGridReorderBanner.setVisibility(View.VISIBLE);
                if (gridSelectedSwapIndex >= 0 && gridSelectedSwapIndex < gridTiles.size()) {
                    txtGridReorderBanner.setText("Đang chọn \"" + gridTiles.get(gridSelectedSwapIndex).label
                            + "\" • Chạm vị trí mới để đổi (hoặc bấm ‹ › sang trang)");
                } else {
                    txtGridReorderBanner.setText("Chế độ sắp xếp: Chạm 2 icon hoặc kéo thả để đổi chỗ • Bấm Xong để lưu");
                }
            }
        }
    }

    private void saveGridTileOrder() {
        List<String> keys = new ArrayList<>();
        for (CarPlayTile t : gridTiles) {
            keys.add(t.getGridKey());
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(AppGridOrderHelper.KEY_GRID_ORDER, AppGridOrderHelper.serializeOrderKeys(keys))
                .apply();
    }

    private void resetGridTileOrderToDefault() {
        if (defaultOrderGridTiles.isEmpty()) return;
        gridTiles.clear();
        gridTiles.addAll(defaultOrderGridTiles);
        gridSelectedSwapIndex = -1;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .remove(AppGridOrderHelper.KEY_GRID_ORDER)
                .apply();
        updateGridReorderUi();
        setGridPage(0, 0);
        Toast.makeText(this, "Đã khôi phục vị trí icon mặc định", Toast.LENGTH_SHORT).show();
    }

    private void swapGridTilesAndSave(int fromIdx, int toIdx) {
        if (!AppGridOrderHelper.swapPositions(gridTiles, fromIdx, toIdx)) return;
        gridSelectedSwapIndex = -1;
        saveGridTileOrder();
        updateGridReorderUi();
        int targetPage = Math.max(0, Math.min(totalGridPages - 1, toIdx / GRID_PAGE_SIZE));
        setGridPage(targetPage, 0);
    }

    private void moveGridTileToPositionAndSave(int fromIdx, int targetIdx) {
        int delta = targetIdx - fromIdx;
        int newIdx = AppGridOrderHelper.moveByOffset(gridTiles, fromIdx, delta);
        if (newIdx < 0) return;
        gridSelectedSwapIndex = -1;
        saveGridTileOrder();
        updateGridReorderUi();
        int targetPage = Math.max(0, Math.min(totalGridPages - 1, newIdx / GRID_PAGE_SIZE));
        setGridPage(targetPage, 0);
    }

    private void handleReorderCellTap(int idx) {
        if (gridSelectedSwapIndex < 0) {
            gridSelectedSwapIndex = idx;
            updateGridReorderUi();
            setGridPage(currentGridPage, 0);
        } else if (gridSelectedSwapIndex == idx) {
            gridSelectedSwapIndex = -1;
            updateGridReorderUi();
            setGridPage(currentGridPage, 0);
        } else {
            swapGridTilesAndSave(gridSelectedSwapIndex, idx);
        }
    }

    private int resolveDropGridIndexOnCurrentPage(float rawX, float rawY, int startIdx) {
        if (carPlayGridStage == null || carPlayGridStage.getWidth() <= 0 || carPlayGridStage.getHeight() <= 0) {
            return -1;
        }
        int[] loc = new int[2];
        carPlayGridStage.getLocationOnScreen(loc);
        float relX = rawX - loc[0];
        float relY = rawY - loc[1];
        if (relX < 0f || relY < 0f || relX > carPlayGridStage.getWidth() || relY > carPlayGridStage.getHeight()) {
            return -1;
        }
        int col = Math.max(0, Math.min(GRID_COLS - 1, (int) (relX * GRID_COLS / carPlayGridStage.getWidth())));
        int row = Math.max(0, Math.min(GRID_ROWS - 1, (int) (relY * GRID_ROWS / carPlayGridStage.getHeight())));
        int idx = startIdx + row * GRID_COLS + col;
        if (gridTiles.isEmpty()) return -1;
        return Math.max(0, Math.min(gridTiles.size() - 1, idx));
    }

    private void setGridPage(int pageIndex, int direction) {
        currentGridPage = Math.max(0, Math.min(totalGridPages - 1, pageIndex));
        carPlayGridStage.removeAllViews();

        final int effectiveIconDp = getEffectiveGridIconDp();
        if (effectiveIconDp != lastRenderedGridIconDp) {
            lastRenderedGridIconDp = effectiveIconDp;
            for (CarPlayTile t : gridTiles) {
                t.cachedIcon = null;
            }
        }
        final int iconPx = CarPlayIcons.dp(this, effectiveIconDp);
        final float labelSp = AppGridOrderHelper.computeLabelTextSp(effectiveIconDp);
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

        final int startIdx = currentGridPage * GRID_PAGE_SIZE;
        int endIdx = startIdx + GRID_PAGE_SIZE;
        for (int i = 0; i < gridTiles.size(); i++) {
            if (i < startIdx || i >= endIdx) {
                gridTiles.get(i).cachedIcon = null;
            }
        }

        LinearLayout pageLayout = new LinearLayout(this);
        pageLayout.setOrientation(LinearLayout.VERTICAL);
        pageLayout.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LayoutInflater inflater = LayoutInflater.from(this);
        for (int r = 0; r < GRID_ROWS; r++) {
            LinearLayout rowLayout = new LinearLayout(this);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            rowLayout.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            rowLayout.setLayoutParams(rowParams);

            for (int c = 0; c < GRID_COLS; c++) {
                final int idx = startIdx + r * GRID_COLS + c;
                final View cell = inflater.inflate(R.layout.item_carplay_app, rowLayout, false);
                LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cell.setLayoutParams(cellParams);

                if (idx < gridTiles.size()) {
                    final CarPlayTile tile = gridTiles.get(idx);
                    ImageView icon = cell.findViewById(R.id.imgCarPlayIcon);
                    TextView label = cell.findViewById(R.id.txtCarPlayLabel);
                    ViewGroup.LayoutParams iconLp = icon.getLayoutParams();
                    if (iconLp != null) {
                        iconLp.width = iconPx;
                        iconLp.height = iconPx;
                        icon.setLayoutParams(iconLp);
                    }
                    icon.setImageDrawable(resolveTileIcon(tile, effectiveIconDp));
                    label.setText(tile.label);
                    label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, labelSp);

                    if (gridReorderMode) {
                        boolean isSelected = (idx == gridSelectedSwapIndex);
                        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                        bg.setCornerRadius(CarPlayIcons.dp(this, 16));
                        if (isSelected) {
                            bg.setColor(0x400A84FF);
                            bg.setStroke(CarPlayIcons.dp(this, 2), 0xFF38BDF8);
                            cell.setScaleX(1.06f);
                            cell.setScaleY(1.06f);
                        } else {
                            bg.setColor(0x220F172A);
                            bg.setStroke(CarPlayIcons.dp(this, 1), 0x45FFFFFF);
                            cell.setScaleX(1.0f);
                            cell.setScaleY(1.0f);
                        }
                        cell.setBackgroundDrawable(bg);
                        cell.setClickable(true);
                        cell.setFocusable(true);

                        final float[] down = new float[2];
                        final boolean[] dragged = {false};
                        cell.setOnTouchListener((v, ev) -> {
                            int act = ev.getActionMasked();
                            if (act == MotionEvent.ACTION_DOWN) {
                                down[0] = ev.getRawX();
                                down[1] = ev.getRawY();
                                dragged[0] = false;
                                return true;
                            } else if (act == MotionEvent.ACTION_MOVE) {
                                float dx = ev.getRawX() - down[0];
                                float dy = ev.getRawY() - down[1];
                                if (!dragged[0] && Math.hypot(dx, dy) > touchSlop) {
                                    dragged[0] = true;
                                    if (v.getParent() != null) {
                                        v.getParent().requestDisallowInterceptTouchEvent(true);
                                    }
                                    v.setScaleX(1.12f);
                                    v.setScaleY(1.12f);
                                    v.setAlpha(0.90f);
                                }
                                if (dragged[0]) {
                                    v.setTranslationX(dx);
                                    v.setTranslationY(dy);
                                }
                                return true;
                            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                                v.setTranslationX(0f);
                                v.setTranslationY(0f);
                                v.setAlpha(1.0f);
                                boolean wasSelected = (idx == gridSelectedSwapIndex);
                                v.setScaleX(wasSelected ? 1.06f : 1.0f);
                                v.setScaleY(wasSelected ? 1.06f : 1.0f);
                                if (dragged[0] && act == MotionEvent.ACTION_UP) {
                                    int dropIdx = resolveDropGridIndexOnCurrentPage(ev.getRawX(), ev.getRawY(), startIdx);
                                    if (dropIdx >= 0 && dropIdx != idx) {
                                        swapGridTilesAndSave(idx, dropIdx);
                                    }
                                } else if (!dragged[0] && act == MotionEvent.ACTION_UP) {
                                    handleReorderCellTap(idx);
                                }
                                dragged[0] = false;
                                return true;
                            }
                            return false;
                        });
                        cell.setOnClickListener(null);
                        cell.setOnLongClickListener(null);
                    } else {
                        cell.setBackgroundResource(0);
                        cell.setScaleX(1.0f);
                        cell.setScaleY(1.0f);
                        cell.setClickable(true);
                        cell.setFocusable(true);
                        cell.setOnTouchListener((v, ev) -> {
                            gridSwipeDetector.onTouchEvent(ev);
                            int act = ev.getActionMasked();
                            if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) && gridSwipeConsumed) {
                                gridSwipeConsumed = false;
                                return true;
                            }
                            return false;
                        });
                        cell.setOnClickListener(v -> launchCarPlayTile(tile));
                        cell.setOnLongClickListener(v -> {
                            handleGridTileLongPress(tile, idx);
                            return true;
                        });
                    }
                } else {
                    cell.setVisibility(View.INVISIBLE);
                }
                rowLayout.addView(cell);
            }
            pageLayout.addView(rowLayout);
        }

        if (direction != 0) {
            TranslateAnimation anim = new TranslateAnimation(
                    TranslateAnimation.RELATIVE_TO_SELF, direction > 0 ? 0.35f : -0.35f,
                    TranslateAnimation.RELATIVE_TO_SELF, 0f,
                    TranslateAnimation.RELATIVE_TO_SELF, 0f,
                    TranslateAnimation.RELATIVE_TO_SELF, 0f);
            anim.setDuration(180L);
            pageLayout.startAnimation(anim);
        }
        carPlayGridStage.addView(pageLayout);
        updateGridPaginationUi();
    }

    private void handleGridTileLongPress(final CarPlayTile tile, final int tileIndex) {
        if (tile == null) return;
        final String dockKey = mapTileToDockKey(tile);
        final boolean alreadyPinned = dockKey != null && customDockKeys.contains(dockKey);

        List<String> opts = new ArrayList<>();
        final int reorderIdx = opts.size();
        opts.add("⇄ Sắp xếp / Đổi vị trí các icon");
        final int moveLeftIdx = (tileIndex > 0) ? opts.size() : -1;
        if (moveLeftIdx >= 0) opts.add("← Di chuyển sang trái");
        final int moveRightIdx = (tileIndex >= 0 && tileIndex + 1 < gridTiles.size()) ? opts.size() : -1;
        if (moveRightIdx >= 0) opts.add("→ Di chuyển sang phải");
        final int moveFirstIdx = (tileIndex > 0) ? opts.size() : -1;
        if (moveFirstIdx >= 0) opts.add("↖ Đưa lên vị trí đầu tiên (Ô 1)");
        final int dockToggleIdx = (dockKey != null) ? opts.size() : -1;
        if (dockToggleIdx >= 0) {
            opts.add(alreadyPinned
                    ? ("Bỏ '" + tile.label + "' khỏi thanh bên trái")
                    : ("Thêm '" + tile.label + "' lên thanh bên trái"));
        }
        final int openDockIdx = opts.size();
        opts.add("Tùy chỉnh thanh bên trái");
        final int launchIdx = opts.size();
        opts.add("Mở " + tile.label);

        showDarkChoiceDialog(tile.label, opts.toArray(new String[0]), -1, idx -> {
            if (idx == reorderIdx) {
                gridReorderMode = true;
                gridSelectedSwapIndex = (tileIndex >= 0 && tileIndex < gridTiles.size()) ? tileIndex : -1;
                updateGridReorderUi();
                setGridPage(currentGridPage, 0);
            } else if (idx == moveLeftIdx) {
                swapGridTilesAndSave(tileIndex, tileIndex - 1);
            } else if (idx == moveRightIdx) {
                swapGridTilesAndSave(tileIndex, tileIndex + 1);
            } else if (idx == moveFirstIdx) {
                moveGridTileToPositionAndSave(tileIndex, 0);
            } else if (idx == dockToggleIdx && dockKey != null) {
                if (alreadyPinned) {
                    if (customDockKeys.size() <= 1) {
                        Toast.makeText(this, "Thanh trái cần giữ ít nhất 1 biểu tượng", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int removeIdx = customDockKeys.indexOf(dockKey);
                    List<String> updated = DockCustomizer.removeDockKeyAt(customDockKeys, removeIdx);
                    customDockKeys.clear();
                    customDockKeys.addAll(updated);
                    Toast.makeText(this, "Đã bỏ khỏi thanh bên trái", Toast.LENGTH_SHORT).show();
                } else {
                    if (customDockKeys.size() >= DockCustomizer.MAX_DOCK_ITEMS) {
                        Toast.makeText(this, "Tối đa " + DockCustomizer.MAX_DOCK_ITEMS + " biểu tượng trên thanh trái", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    List<String> updated = DockCustomizer.addDockKey(customDockKeys, dockKey);
                    customDockKeys.clear();
                    customDockKeys.addAll(updated);
                    Toast.makeText(this, "Đã ghim lên thanh bên trái", Toast.LENGTH_SHORT).show();
                }
                DockCustomizer.saveDockKeys(getSharedPreferences(PREFS_NAME, MODE_PRIVATE), customDockKeys);
                rebuildDockItems();
            } else if (idx == openDockIdx) {
                openDockCustomizeDialog();
            } else if (idx == launchIdx) {
                launchCarPlayTile(tile);
            }
        });
    }

    private static String mapTileToDockKey(CarPlayTile tile) {
        if (tile.packageName != null && !tile.packageName.isEmpty()) {
            return DockCustomizer.PKG_PREFIX + tile.packageName;
        }
        if (tile.iconType == CarPlayIcons.ICON_CALENDAR) return DockCustomizer.KEY_CALENDAR;
        if (tile.iconType == CarPlayIcons.ICON_BLUETOOTH) return DockCustomizer.KEY_BLUETOOTH;
        if (tile.iconType == CarPlayIcons.ICON_NOW_PLAYING) return DockCustomizer.KEY_MUSIC;
        if (tile.iconType == CarPlayIcons.ICON_LOCAL_MEDIA) return DockCustomizer.KEY_LOCAL;
        if (tile.iconType == CarPlayIcons.ICON_SPEED_BUBBLE) return DockCustomizer.KEY_SPEED;
        if (tile.iconType == CarPlayIcons.ICON_WALLPAPER) return DockCustomizer.KEY_WALLPAPER;
        if (tile.iconType == CarPlayIcons.ICON_SETTINGS) return DockCustomizer.KEY_SETTINGS;
        if (tile.iconType == CarPlayIcons.ICON_HOME) return DockCustomizer.KEY_HOME;
        return null;
    }

    private void launchCarPlayTile(CarPlayTile tile) {
        if (tile.action != null) {
            tile.action.run();
        } else if (tile.packageName != null) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(tile.packageName);
            if (launch != null) {
                try {
                    startActivity(launch);
                } catch (Exception e) {
                    Toast.makeText(this, "Không mở được " + tile.label, Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void updateGridPaginationUi() {
        btnPagePrev.setAlpha(currentGridPage > 0 ? 1.0f : 0.35f);
        btnPageNext.setAlpha(currentGridPage + 1 < totalGridPages ? 1.0f : 0.35f);

        layoutPageDots.removeAllViews();
        int dotSize = CarPlayIcons.dp(this, 7);
        int dotGap = CarPlayIcons.dp(this, 6);
        for (int i = 0; i < totalGridPages; i++) {
            final int target = i;
            View dot = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dotSize, dotSize);
            lp.leftMargin = dotGap;
            lp.rightMargin = dotGap;
            dot.setLayoutParams(lp);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(i == currentGridPage ? 0xFFFFFFFF : 0x55FFFFFF);
            dot.setBackgroundDrawable(circle);
            dot.setOnClickListener(v -> {
                if (target != currentGridPage) {
                    setGridPage(target, target > currentGridPage ? 1 : -1);
                }
            });
            layoutPageDots.addView(dot);
        }
    }

    private void openSettings(String action, String label) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this, "Không mở được cài đặt " + label, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private boolean hasBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void showBluetoothManagerDialog() {
        if (!isAnyPlaying()) {
            releaseAudioFocusOnly();
        }
        if (Build.VERSION.SDK_INT >= 31 && !hasBluetoothPermissions()) {
            requestPermissions(new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE
            }, REQ_BT_PERM);
            return;
        }
        BluetoothAdapter bt = null;
        try {
            bt = BluetoothAdapter.getDefaultAdapter();
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }
        final BluetoothAdapter adapter = bt;
        boolean enabled = false;
        String devName = "CarKitKat";
        int scanMode = BluetoothAdapter.SCAN_MODE_NONE;
        int bondedCount = 0;
        if (adapter != null) {
            try {
                enabled = adapter.isEnabled();
                String rawName = adapter.getName();
                if (rawName != null && !rawName.isEmpty()) {
                    devName = rawName;
                }
                scanMode = adapter.getScanMode();
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded != null) {
                    bondedCount = bonded.size();
                }
            } catch (SecurityException ignored) {
            } catch (Exception ignored) {
            }
        }

        String statusTitle;
        if (adapter == null) {
            statusTitle = "Bluetooth • Dùng App BT gốc đầu xe";
        } else if (!enabled) {
            statusTitle = "Bluetooth đang TẮT (" + devName + ")";
        } else if (scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE) {
            statusTitle = "Bluetooth BẬT • Đang cho ĐT dò tìm (" + devName + ")";
        } else {
            statusTitle = "Bluetooth BẬT • " + devName + " (" + bondedCount + " đã lưu)";
        }

        String[] opts = new String[]{
                btParallelAudioEnabled
                        ? "Song song Bluetooth + Nhạc: ĐANG BẬT (Chạm để tắt)"
                        : "Song song Bluetooth + Nhạc: ĐANG TẮT (Chạm để bật)",
                "Hướng dẫn nghe song song Cảnh báo biển báo ĐT",
                enabled ? "Tắt Bluetooth Android" : "Bật Bluetooth Android ngay",
                "Cho điện thoại dò tìm thấy đầu xe (300 giây)",
                "Thiết bị đã lưu & Quét kết nối (" + bondedCount + ")",
                "Mở App Bluetooth gốc của đầu xe",
                "Mở Cài đặt Bluetooth Android (Hệ thống)"
        };
        showDarkChoiceDialog(statusTitle, opts, -1, idx -> {
            if (idx == 0) {
                toggleBtParallelAudio();
            } else if (idx == 1) {
                BluetoothAudioMixHelper.showTrafficAlertBtGuideDialog(this);
            } else if (idx == 2) {
                if (adapter == null) {
                    launchOemBluetoothApp();
                    return;
                }
                try {
                    if (adapter.isEnabled()) {
                        adapter.disable();
                        Toast.makeText(this, "Đang tắt Bluetooth...", Toast.LENGTH_SHORT).show();
                    } else {
                        adapter.enable();
                        Toast.makeText(this, "Đang bật Bluetooth...", Toast.LENGTH_SHORT).show();
                    }
                    mainHandler.postDelayed(() -> {
                        if (!isFinishing()) showBluetoothManagerDialog();
                    }, 900L);
                } catch (SecurityException e) {
                    openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
                } catch (Exception e) {
                    openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
                }
            } else if (idx == 3) {
                if (adapter == null) {
                    launchOemBluetoothApp();
                    return;
                }
                try {
                    if (!adapter.isEnabled()) {
                        adapter.enable();
                    }
                    Intent discover = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
                    discover.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300);
                    startActivity(discover);
                } catch (SecurityException e) {
                    openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
                } catch (Exception e) {
                    openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
                }
            } else if (idx == 4) {
                if (adapter == null) {
                    Toast.makeText(this, "Chip BT do đầu xe quản lý — mở App BT gốc", Toast.LENGTH_SHORT).show();
                    launchOemBluetoothApp();
                } else {
                    showBluetoothDevicesDialog(adapter);
                }
            } else if (idx == 5) {
                launchOemBluetoothApp();
            } else if (idx == 6) {
                openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
            }
        });
    }

    private void showBluetoothDevicesDialog(final BluetoothAdapter adapter) {
        if (isFinishing()) return;
        try {
            if (!adapter.isEnabled()) {
                adapter.enable();
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }

        final List<BluetoothDevice> devices = new ArrayList<>();
        final List<String> rows = new ArrayList<>();
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    if (d == null) continue;
                    String rawName = d.getName();
                    String n = rawName != null && !rawName.isEmpty() ? rawName : "Thiết bị Bluetooth";
                    devices.add(d);
                    rows.add("[Đã lưu] " + n + " (" + d.getAddress() + ")");
                }
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }
        if (rows.isEmpty()) {
            rows.add("Đang quét thiết bị Bluetooth xung quanh...");
        }

        final ArrayAdapter<String> listAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows);
        ListView lv = new ListView(this);
        lv.setAdapter(listAdapter);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("Chọn thiết bị Bluetooth để ghép / kết nối")
                .setView(lv)
                .setPositiveButton("Mở Cài đặt BT", (d, w) -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth"))
                .setNegativeButton("Đóng", null);
        final AlertDialog dialog = builder.create();

        final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String action = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                    BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (dev == null) return;
                    for (BluetoothDevice existing : devices) {
                        if (dev.getAddress().equals(existing.getAddress())) return;
                    }
                    String n = null;
                    try {
                        n = dev.getName();
                    } catch (SecurityException ignored) {
                    } catch (Exception ignored) {
                    }
                    if (n == null || n.isEmpty()) n = "Thiết bị mới";
                    if (devices.isEmpty() && rows.size() == 1 && rows.get(0).startsWith("Đang quét")) {
                        rows.clear();
                    }
                    devices.add(dev);
                    rows.add("[Mới tìm] " + n + " (" + dev.getAddress() + ")");
                    listAdapter.notifyDataSetChanged();
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                    if (devices.isEmpty()) {
                        rows.clear();
                        rows.add("Không thấy thiết bị mới — thử mở Cho ĐT dò tìm xe");
                        listAdapter.notifyDataSetChanged();
                    }
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        try {
            registerReceiver(scanReceiver, filter);
            if (adapter.isDiscovering()) adapter.cancelDiscovery();
            adapter.startDiscovery();
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }

        lv.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < 0 || pos >= devices.size()) return;
            BluetoothDevice chosen = devices.get(pos);
            try {
                adapter.cancelDiscovery();
            } catch (SecurityException ignored) {
            } catch (Exception ignored) {
            }
            dialog.dismiss();
            try {
                if (chosen.getBondState() == BluetoothDevice.BOND_BONDED) {
                    connectBluetoothProfiles(adapter, chosen);
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                    boolean started = chosen.createBond();
                    String name = chosen.getName() != null ? chosen.getName() : chosen.getAddress();
                    Toast.makeText(this,
                            started ? ("Đang ghép đôi với " + name + "...") : "Mở Cài đặt BT để ghép đôi",
                            Toast.LENGTH_SHORT).show();
                    if (!started) openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
                } else {
                    openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
                }
            } catch (SecurityException e) {
                openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
            } catch (Exception e) {
                openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
            }
        });

        dialog.setOnDismissListener(d -> {
            try {
                adapter.cancelDiscovery();
            } catch (SecurityException ignored) {
            } catch (Exception ignored) {
            }
            try {
                unregisterReceiver(scanReceiver);
            } catch (Exception ignored) {
            }
        });
        dialog.show();
    }

    private void connectBluetoothProfiles(final BluetoothAdapter adapter, final BluetoothDevice device) {
        String name = device.getAddress();
        try {
            String rawName = device.getName();
            if (rawName != null && !rawName.isEmpty()) {
                name = rawName;
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }
        Toast.makeText(this, "Đang kết nối âm thanh A2DP/HFP & mạng BT tới " + name + "...", Toast.LENGTH_SHORT).show();
        final String devName = name;
        BluetoothAudioMixHelper.connectHeadUnitBluetoothProfiles(this, adapter, device, () -> {
            Toast.makeText(this, "Mở Cài đặt BT để chọn " + devName, Toast.LENGTH_SHORT).show();
            openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
        });
    }

    private void launchOemBluetoothApp() {
        if (btParallelAudioEnabled) {
            releaseAudioFocusOnly();
            if (isAnyPlaying()) {
                syncBackgroundAudioService(true);
                Toast.makeText(this, "Đang mở Bluetooth — nhạc app vẫn giữ phát song song", Toast.LENGTH_SHORT).show();
            }
        } else if (isAnyPlaying()) {
            pauseActivePlayback();
        } else {
            releaseAudioFocusOnly();
        }
        PackageManager pm = getPackageManager();
        String[] knownBtPkgs = new String[]{
                "com.xyauto.bt", "com.syu.bt", "com.ts.bt", "com.tw.bt",
                "com.forfan.bt", "com.nwd.bt", "com.goodocom.gocsdk",
                "com.qf.bt", "com.car.bt", "com.autochips.bluetooth", "com.mediatek.bluetooth"
        };
        for (String pkg : knownBtPkgs) {
            try {
                Intent i = pm.getLaunchIntentForPackage(pkg);
                if (i != null) {
                    startActivity(i);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        try {
            Intent query = new Intent(Intent.ACTION_MAIN, null);
            query.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);
            String myPkg = getPackageName();
            for (ResolveInfo ri : resolved) {
                String pkg = ri.activityInfo.packageName;
                if (myPkg.equals(pkg) || "com.android.settings".equals(pkg)) continue;
                String pkgLower = pkg.toLowerCase(Locale.ROOT);
                CharSequence lblCs = ri.loadLabel(pm);
                String lblLower = lblCs != null ? lblCs.toString().toLowerCase(Locale.ROOT) : "";
                if (pkgLower.contains(".bt") || pkgLower.contains("bluetooth") || pkgLower.contains("goc")
                        || lblLower.contains("bluetooth") || lblLower.contains("bt music") || lblLower.contains("bt phone")) {
                    Intent launch = pm.getLaunchIntentForPackage(pkg);
                    if (launch != null) {
                        startActivity(launch);
                        return;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth");
    }

    private ResolveInfo resolveDefaultHomeInfo() {
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        try {
            return getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isDefaultHomeLauncher() {
        ResolveInfo res = resolveDefaultHomeInfo();
        return res != null && res.activityInfo != null
                && getPackageName().equals(res.activityInfo.packageName);
    }

    private void openOriginalCarHomeScreen() {
        try {
            PackageManager pm = getPackageManager();
            String selfPkg = getPackageName();
            Intent homeQuery = new Intent(Intent.ACTION_MAIN);
            homeQuery.addCategory(Intent.CATEGORY_HOME);
            List<ResolveInfo> resolved = pm.queryIntentActivities(homeQuery, 0);
            if (resolved != null && !resolved.isEmpty()) {
                List<String> pkgs = new ArrayList<>();
                for (ResolveInfo ri : resolved) {
                    pkgs.add(ri != null && ri.activityInfo != null ? ri.activityInfo.packageName : "");
                }
                int bestIdx = pickBestOriginalHomeIndex(pkgs, selfPkg);
                if (bestIdx >= 0 && bestIdx < resolved.size()) {
                    ResolveInfo chosen = resolved.get(bestIdx);
                    Intent target = new Intent(Intent.ACTION_MAIN);
                    target.addCategory(Intent.CATEGORY_HOME);
                    target.setComponent(new ComponentName(
                            chosen.activityInfo.packageName,
                            chosen.activityInfo.name));
                    target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                    startActivity(target);
                    return;
                }
            }
            if (!isDefaultHomeLauncher()) {
                Intent genericHome = new Intent(Intent.ACTION_MAIN);
                genericHome.addCategory(Intent.CATEGORY_HOME);
                genericHome.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(genericHome);
                return;
            }
        } catch (Exception ignored) {
        }
        if (moveTaskToBack(true)) {
            return;
        }
        if (isShowingAppGrid) {
            showAppGridPage(false);
        }
        Toast.makeText(this, "Không tìm thấy màn hình chính gốc khác trên đầu xe", Toast.LENGTH_SHORT).show();
    }

    static int pickBestOriginalHomeIndex(List<String> packageNames, String selfPkg) {
        if (packageNames == null || packageNames.isEmpty()) return -1;
        int bestIdx = -1;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < packageNames.size(); i++) {
            String pkg = packageNames.get(i);
            if (pkg == null || pkg.isEmpty()) continue;
            if (pkg.equals(selfPkg)) continue;
            String low = pkg.toLowerCase(Locale.ROOT);
            if ("android".equals(low)
                    || "com.android.internal.app".equals(low)
                    || low.contains("resolver")
                    || low.contains("fallback")) {
                continue;
            }
            int score = 10;
            if (low.contains("provision") || low.contains("setupwizard")) {
                score -= 50;
            }
            if (low.contains("launcher") || low.contains("home") || low.contains("mainui")) {
                score += 20;
            }
            if (low.contains("toyota") || low.contains("car") || low.contains("mtc")
                    || low.contains("xyauto") || low.contains("fyt")
                    || low.startsWith("com.ts.") || low.startsWith("com.tw.")) {
                score += 15;
            }
            if (score > bestScore) {
                bestScore = score;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private void showHomeLauncherMenu() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean autoBoot = prefs.getBoolean(KEY_AUTO_START_BOOT, true);
        ResolveInfo currentHome = resolveDefaultHomeInfo();
        final String curPkg = (currentHome != null && currentHome.activityInfo != null)
                ? currentHome.activityInfo.packageName
                : null;
        final boolean isMine = curPkg != null && getPackageName().equals(curPkg);
        final boolean hasLockedOldHome = curPkg != null && !isMine && !"android".equals(curPkg);

        String title;
        if (isMine) {
            title = "Màn hình chính: Đang dùng Toyota";
        } else if (hasLockedOldHome) {
            CharSequence lbl = currentHome.loadLabel(getPackageManager());
            title = "Màn chính hiện tại: " + (lbl != null ? lbl : curPkg);
        } else {
            title = "Đặt làm Màn hình chính (Home)";
        }

        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            labels.add(isMine ? "Đổi lại Launcher mặc định khác" : "Chọn Toyota làm Màn hình chính");
            actions.add(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                } catch (Exception e) {
                    launchSystemHomePicker();
                }
            });
        } else {
            if (isMine) {
                labels.add("Đổi về màn hình gốc (Xóa mặc định Toyota)");
                actions.add(() -> openAppDetailsForPackage(getPackageName()));
            } else if (hasLockedOldHome) {
                CharSequence lbl = currentHome.loadLabel(getPackageManager());
                labels.add("Bước 1: Xóa mặc định (" + (lbl != null ? lbl : curPkg) + ")");
                actions.add(() -> openAppDetailsForPackage(curPkg));
                labels.add("Bước 2: Chọn Toyota -> Luôn chọn");
                actions.add(this::launchSystemHomePicker);
            } else {
                labels.add("Đặt làm Màn chính (Chọn Toyota -> Luôn chọn)");
                actions.add(this::launchSystemHomePicker);
            }
        }

        labels.add("Tự mở khi bật khóa xe: " + (autoBoot ? "Đang BẬT" : "Đang TẮT"));
        actions.add(() -> {
            boolean next = !prefs.getBoolean(KEY_AUTO_START_BOOT, true);
            prefs.edit().putBoolean(KEY_AUTO_START_BOOT, next).apply();
            Toast.makeText(this, next
                    ? "Đã BẬT tự mở Toyota khi khởi động đầu xe"
                    : "Đã TẮT tự mở khi khởi động đầu xe", Toast.LENGTH_SHORT).show();
        });

        showDarkChoiceDialog(title, labels.toArray(new String[0]), -1, idx -> {
            if (idx >= 0 && idx < actions.size()) {
                actions.get(idx).run();
            }
        });
    }

    private void openAppDetailsForPackage(String pkg) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + pkg));
            startActivity(i);
            Toast.makeText(this, "Kéo xuống bấm 'Xóa mặc định' (Clear defaults), rồi bấm nút Home", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            openSettings(Settings.ACTION_SETTINGS, "Ứng dụng");
        }
    }

    private void launchSystemHomePicker() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
        } catch (Exception e) {
            Toast.makeText(this, "Hãy bấm nút Home vật lý trên đầu xe rồi chọn Toyota -> Luôn chọn", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (webCustomView != null && youtubeWebView != null && webCustomCallback != null) {
            webFullscreenContainer.removeView(webCustomView);
            webFullscreenContainer.setVisibility(View.GONE);
            webCustomView = null;
            webCustomCallback.onCustomViewHidden();
            webCustomCallback = null;
        }
        if (layoutRemoteSheet != null) layoutRemoteSheet.setVisibility(View.GONE);
        if (layoutSearchResults != null) layoutSearchResults.setVisibility(View.GONE);
        if (isRouteExpanded && !dualAppMode) setRouteExpanded(false);
        if (isFullscreen) setFullscreen(false);
        if (isShowingWallpaperPicker) hideWallpaperPickerLayoutOnly();
        boolean openGrid = intent != null && intent.getBooleanExtra(EXTRA_OPEN_APP_GRID, false);
        if (isShowingAppGrid != openGrid) {
            showAppGridPage(openGrid);
        }
        enableImmersiveMode();
    }

    @Override
    public void onBackPressed() {
        if (webCustomView != null && youtubeWebView != null && webCustomCallback != null) {
            webFullscreenContainer.removeView(webCustomView);
            webFullscreenContainer.setVisibility(View.GONE);
            webCustomView = null;
            webCustomCallback.onCustomViewHidden();
            webCustomCallback = null;
            enableImmersiveMode();
            return;
        }
        if (layoutRemoteSheet.getVisibility() == View.VISIBLE) {
            hideRemoteSheet();
            return;
        }
        if (sideKeyboardVisible) {
            hideOneSideKeyboard();
            return;
        }
        hideYtSuggestPanel();
        if (layoutSearchResults.getVisibility() == View.VISIBLE) {
            layoutSearchResults.setVisibility(View.GONE);
            return;
        }
        if (layoutMapTypePopover != null && layoutMapTypePopover.getVisibility() == View.VISIBLE) {
            layoutMapTypePopover.setVisibility(View.GONE);
            return;
        }
        if (layoutMapStepsSheet != null && layoutMapStepsSheet.getVisibility() == View.VISIBLE) {
            layoutMapStepsSheet.setVisibility(View.GONE);
            return;
        }
        if (routePreviewVisible) {
            showRoutePreviewPanel(false);
            return;
        }
        if (isRouteExpanded && !dualAppMode) {
            setRouteExpanded(false);
            return;
        }
        if (isShowingWallpaperPicker) {
            showWallpaperPickerPage(false, false);
            return;
        }
        if (isShowingAppGrid) {
            if (gridReorderMode) {
                setGridReorderMode(false);
                return;
            }
            showAppGridPage(false);
            return;
        }
        if (isFullscreen) {
            setFullscreen(false);
            return;
        }
        if (returnToAudioStageOnChannelBack && activeYtNavTab == YT_NAV_CHANNELS && hasActiveTrackLoaded()) {
            handleMediaCardBack();
            return;
        }
        if (isDefaultHomeLauncher()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY_PERM) {
            if (SpeedBubbleService.canDrawSystemOverlay(this)) {
                setSystemSpeedBubbleEnabled(true);
                Toast.makeText(this, "Đã bật bong bóng tốc độ nổi trên mọi app!", Toast.LENGTH_SHORT).show();
            } else {
                setSystemSpeedBubbleEnabled(false);
                Toast.makeText(this, "Chưa cấp quyền Vẽ trên ứng dụng khác", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQ_OVERLAY_PERM_VIRTUAL_NAV) {
            if (SpeedBubbleService.canDrawSystemOverlay(this)) {
                applyVirtualNavEnabled(true);
                Toast.makeText(this, "Đã bật phím ảo bên trái màn hình!", Toast.LENGTH_SHORT).show();
            } else {
                applyVirtualNavEnabled(false);
                Toast.makeText(this, "Chưa cấp quyền Vẽ trên ứng dụng khác", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        launcherVisible = true;
        enableImmersiveMode();
        if (bluetoothAudioMixHelper != null) {
            bluetoothAudioMixHelper.start();
        }
        registerNetworkStatusMonitor();
        updateSignalAndRemoteStatus();
        initSteeringWheelSessionOnly();
        if (isAnyPlaying()) {
            claimSteeringWheelMediaFocus();
            applyCurrentMixedVolumeToPlayer();
        }
        if (youtubeWebView != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB && webEngineActive) {
            youtubeWebView.onResume();
        }
        mainHandler.removeCallbacks(clockTick);
        mainHandler.post(clockTick);
        uiStallMonitor.start();
        startGpsUpdates();
        updateSpeedUi(latestSpeedKmh);
        if (mapSpeedSignGauge != null) {
            mapSpeedSignGauge.setTelemetry(getDisplaySpeedKmh(), activeSpeedLimitKmh, mapDarkStyle);
        }
        if (speedBubbleView != null && inAppSpeedBubbleEnabled) {
            speedBubbleView.setVisibility(View.VISIBLE);
            speedBubbleView.invalidate();
        }
        if (sysSpeedBubbleEnabled) {
            SpeedBubbleService.syncOverlay(this, false, getDisplaySpeedKmh());
        }
        if (virtualNavEnabled) {
            VirtualNavService.syncOverlay(this, true);
        }
        SettingsModalHelper.refreshActiveIfOpen();
        refreshUsbStorageAndMediaAsync(false);
    }

    @Override
    protected void onPause() {
        launcherVisible = false;
        super.onPause();
        mainHandler.removeCallbacks(clockTick);
        uiStallMonitor.stop();
        stopGpsUpdates();
        if (telemetryDirty) {
            tripTracker.saveToPrefs(tripPrefs());
            telemetryDirty = false;
        }
        if (oneSideKeyboard != null) {
            oneSideKeyboard.stopRepeatDelete();
        }
        if (sysSpeedBubbleEnabled) {
            SpeedBubbleService.syncOverlay(this, true, getDisplaySpeedKmh());
        }
        if (!backgroundAudioEnabled) {
            if (player != null) player.pause();
            stopWaitingForNetwork();
        }
        if (youtubeWebView != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB && webEngineActive) {
            if (!backgroundAudioEnabled) {
                evalWebJs(webFallbackMobileMode
                        ? "var v=document.querySelector('video');if(v){window.__carUserPaused=true;v.pause();}"
                        : "ytPause();");
                youtubeWebView.onPause();
            }
        }
        syncBackgroundAudioService(isAnyPlaying());
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level < TRIM_MEMORY_RUNNING_LOW) return;
        if (!isShowingAppGrid) {
            clearHiddenGridMemory();
        }
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            CarPlayRouteView.clearSharedTileCache();
            ytThumbCache.evictAll();
            if (wallpaperView != null) wallpaperView.releaseCache();
        } else {
            // Đang dùng app mà máy hơi thiếu RAM: bỏ hết ô bản đồ thì phải đọc lại ngay, vừa lag vừa chẳng đỡ được gì.
            CarPlayRouteView.halveSharedTileCache();
            if (level >= TRIM_MEMORY_RUNNING_CRITICAL) ytThumbCache.evictAll();
        }
    }

    @Override
    protected void onDestroy() {
        launcherRunning = false;
        launcherVisible = false;
        if (activeInstance == this) {
            activeInstance = null;
        }
        TypingDialog.forgetSpareKeyboard();
        super.onDestroy();
        mainHandler.removeCallbacks(clockTick);
        mainHandler.removeCallbacks(hideSeekBadgeTask);
        mainHandler.removeCallbacks(remoteSheetRefreshTask);
        mainHandler.removeCallbacks(homeFeedRetryTask);
        mainHandler.removeCallbacks(networkBackTask);
        beginNewRequest(); // kết quả YouTube về sau lúc này đều bị bỏ qua
        cancelSearch();
        ++ytFeedSeq;
        stopRouteSimulation();
        MediaButtonReceiver.setActiveHandler(null);
        releaseSteeringWheelMediaFocus();
        unregisterNetworkStatusMonitor();
        unregisterUsbStorageMonitor();
        BackgroundAudioService.stopService(this);
        if (bluetoothAudioMixHelper != null) {
            bluetoothAudioMixHelper.stop();
            bluetoothAudioMixHelper = null;
        }
        if (voiceNavigator != null) {
            voiceNavigator.shutdown();
            voiceNavigator = null;
        }
        CarPlayRouteView.clearSharedTileCache();
        CarThreads.start("nsd-stop", CarThreads.CAN_WAIT, this::unregisterCarPlayNsdService);
        if (remoteServer != null) remoteServer.stop();
        if (carHotspotHelper != null) carHotspotHelper.stopHotspot();
        if (offlineVectorTileProvider != null) offlineVectorTileProvider.close();
        if (offlinePlaceIndex != null) offlinePlaceIndex.close();
        if (trafficAlertStore != null) trafficAlertStore.close();
        if (player != null) player.release();
        if (youtubeWebView != null) {
            youtubeWebView.loadUrl("about:blank");
            youtubeWebView.destroy();
        }
        if (ytResolver != null) ytResolver.shutdown();
        thumbExecutor.shutdownNow();
        roadInfoExecutor.shutdownNow();
        statusExecutor.shutdownNow();
        ytThumbCache.evictAll();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private static final class CarPlayTile implements AppGridOrderHelper.KeyedItem {
        final String label;
        final int iconType;
        final String packageName;
        final ResolveInfo resolveInfo;
        final Runnable action;
        final String gridKey;
        Drawable cachedIcon;
        /** Biểu tượng gốc của app, đọc sẵn trên luồng nền. */
        volatile Drawable appIcon;

        CarPlayTile(
                String label,
                int iconType,
                String packageName,
                ResolveInfo resolveInfo,
                Runnable action,
                String gridKey) {
            this.label = label;
            this.iconType = iconType;
            this.packageName = packageName;
            this.resolveInfo = resolveInfo;
            this.action = action;
            this.gridKey = gridKey != null ? gridKey : "";
        }

        @Override
        public String getGridKey() {
            return gridKey;
        }
    }
}
