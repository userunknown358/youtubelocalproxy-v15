package com.viitube.proxy;

import java.util.List;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The settings of the proxy. The first screen is the list of categories, and each of them opens
 * a page of its own with the options under it, so no screen is a wall of text. The views are
 * built in code because the app runs on Android 2.3, where the preference screens of later
 * versions are not available.
 */
public class SettingsActivity extends Activity {

    /** Which page to show; without it the screen is the list of categories. */
    static final String EXTRA_CATEGORY = "com.viitube.proxy.CATEGORY";

    private static final String PLAYBACK = "playback";
    private static final String WATCH = "watch";
    private static final String DATA = "data";
    private static final String STORAGE = "storage";
    private static final String BLOCKED = "blocked";
    private static final String LAYOUT = "layout";
    private static final String MODMENU = "modmenu";
    private static final String DATEFILTER = "datefilter";
    private static final String COUNTRIES = "countries";

    /** Ids of the playback formats, as the radio buttons use them. */
    private static final int MODE_360P = 101;
    private static final int MODE_1080P = 102;
    private static final int MODE_AUDIO = 103;
    private static final int MODE_MUX720 = 104;
    private static final int MODE_SELECT = 105;
    private static final int MODE_MUX1080 = 106;

    /** Ids of the audio-quality radio buttons. */
    private static final int AUDIO_HIGH = 201;
    private static final int AUDIO_NORMAL = 202;
    private static final int AUDIO_LOW = 203;

    /**
     * Keeps "Select in app" available only while there is something to play the qualities above
     * 360p from: an Invidious instance, or the token this phone mints for YouTube's own streams.
     */
    private static final class InstanceWatcher implements TextWatcher {
        private final RadioButton select;
        private final RadioGroup modes;
        private final CheckBox token;

        InstanceWatcher(RadioButton select, RadioGroup modes, CheckBox token) {
            this.select = select;
            this.modes = modes;
            this.token = token;
        }

        /** The proxy's own Invidious is always there, so every quality can be offered. */
        boolean possible() {
            return true;
        }

        void update() {
            boolean possible = possible();
            select.setEnabled(possible);
            if (!possible && select.isChecked()) modes.check(MODE_360P);
        }

        @Override
        public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

        @Override
        public void onTextChanged(CharSequence text, int start, int before, int count) { }

        @Override
        public void afterTextChanged(Editable text) {
            update();
        }
    }

    /** Turning the token on is the other way to make "Select in app" available. */
    private static final class TokenWatcher
            implements android.widget.CompoundButton.OnCheckedChangeListener {
        private final InstanceWatcher watcher;

        TokenWatcher(InstanceWatcher watcher) {
            this.watcher = watcher;
        }

        @Override
        public void onCheckedChanged(android.widget.CompoundButton button, boolean checked) {
            watcher.update();
        }
    }

    /**
     * The listeners and the thread are named classes on purpose: D8 4.0.52, the dexer of this
     * build, fails with a NullPointerException on an anonymous class that holds on to the
     * activity around it.
     */
    private static final class OpenCategory implements View.OnClickListener {
        private final Activity screen;
        private final String category;

        OpenCategory(Activity screen, String category) {
            this.screen = screen;
            this.category = category;
        }

        @Override
        public void onClick(View view) {
            Intent intent = new Intent(screen, SettingsActivity.class);
            intent.putExtra(EXTRA_CATEGORY, category);
            screen.startActivity(intent);
        }
    }

    private static final class SaveAndClose implements View.OnClickListener {
        private final SettingsActivity screen;

        SaveAndClose(SettingsActivity screen) {
            this.screen = screen;
        }

        @Override
        public void onClick(View view) {
            if (screen.apply()) {
                Toast.makeText(screen, "Settings saved", Toast.LENGTH_SHORT).show();
                screen.finish();
            }
        }
    }

    private static final class ResetInstance implements View.OnClickListener {
        private final SettingsActivity screen;

        ResetInstance(SettingsActivity screen) {
            this.screen = screen;
        }

        @Override
        public void onClick(View view) {
            screen.resetInstance();
        }
    }

    private static final class ClearCache implements View.OnClickListener {
        private final SettingsActivity screen;
        private final Button button;

        ClearCache(SettingsActivity screen, Button button) {
            this.screen = screen;
            this.button = button;
        }

        @Override
        public void onClick(View view) {
            screen.clearCache(button);
        }
    }

    /** Deleting the files can take a moment on an old phone, so not on the interface thread. */
    private static final class ClearCacheTask implements Runnable {
        private final SettingsActivity screen;
        private final Button button;

        ClearCacheTask(SettingsActivity screen, Button button) {
            this.screen = screen;
            this.button = button;
        }

        @Override
        public void run() {
            CacheReset.Result result = CacheReset.clear(screen.getApplicationContext());
            screen.runOnUiThread(new ClearCacheDone(screen, button, result));
        }
    }

    private static final class ClearCacheDone implements Runnable {
        private final SettingsActivity screen;
        private final Button button;
        private final CacheReset.Result result;

        ClearCacheDone(SettingsActivity screen, Button button, CacheReset.Result result) {
            this.screen = screen;
            this.button = button;
            this.result = result;
        }

        @Override
        public void run() {
            button.setText("Clear cache");
            button.setEnabled(true);
            Toast.makeText(screen, result.describe(), Toast.LENGTH_SHORT).show();
        }
    }

    private Config config;
    private float density;
    private String category;
    private EditText apiKey;
    private CheckBox dumpProtobufs, dumpForce;
    private Button account;
    private RadioGroup playbackModes;
    private RadioGroup audioQuality;
    private CheckBox comments;
    private CheckBox renderCommentImages;
    private CheckBox commentsTitleIcon;
    private CheckBox postsFullWidth;
    private CheckBox captions;
    private CheckBox ryd;
    private EditText invidious;
    private EditText invidiousList;
    private CheckBox youtubeStreams, thirdParty, selfHost;
    private CheckBox poToken;
    private CheckBox preload;
    private CheckBox newLayout;
    private CheckBox swapShorts;
    private CheckBox shortsShelf;
    private CheckBox headerCreate;
    private CheckBox pivotCreate;
    private Spinner createLabel, createIcon, createDest, commentsHeader, descHeader;
    private CheckBox darkTheme;
    private CheckBox lightCommentsText;
    private CheckBox commentsFollowTheme;
    private CheckBox creatorHeart;
    private CheckBox subsShelf;
    private CheckBox dateFilterOn;
    private EditText dateFilterDate;
    private EditText dateFilterMonths;
    private EditText hiddenCountries;
    private EditText ownButtonStyle;
    private EditText styleFinder;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = Config.get(this);
        density = getResources().getDisplayMetrics().density;
        category = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_CATEGORY);

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(16);
        screen.setPadding(padding, padding, padding, padding);

        if (category == null) {
            setTitle("Settings");
            categories(screen);
        } else if (PLAYBACK.equals(category)) {
            setTitle("Playback");
            playback(screen);
            saveButton(screen);
        } else if (WATCH.equals(category)) {
            setTitle("Watch page");
            watchPage(screen);
            saveButton(screen);
        } else if (DATA.equals(category)) {
            setTitle("Data");
            data(screen);
            saveButton(screen);
        } else if (LAYOUT.equals(category)) {
            setTitle("Layout");
            layout(screen);
            saveButton(screen);
        } else if (MODMENU.equals(category)) {
            setTitle("Mod Menu");
            modMenu(screen);
            saveButton(screen);
        } else if (BLOCKED.equals(category)) {
            setTitle("Blocked");
            blocked(screen);
        } else if (COUNTRIES.equals(category)) {
            setTitle("Hidden countries");
            countries(screen);
            saveButton(screen);
        } else if (DATEFILTER.equals(category)) {
            setTitle("Date filter");
            dateFilter(screen);
            saveButton(screen);
        } else {
            setTitle("Storage");
            storage(screen);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(screen);
        setContentView(scroll);
    }

    /** What is typed in is kept when the page is left by the back key as well. */
    @Override
    protected void onPause() {
        super.onPause();
        if (category != null && !STORAGE.equals(category) && !BLOCKED.equals(category)
                && !isFinishing()) apply();
    }

    // ------------------------------------------------------------------ the first screen

    private void categories(LinearLayout screen) {
        TextView hint = hint("What the proxy serves to the YouTube apps, and what it keeps on "
                + "this phone.");
        hint.setPadding(0, 0, 0, dp(6));
        screen.addView(hint);

        row(screen, PLAYBACK, "Playback", android.R.drawable.ic_media_play,
                "Which file the apps play, and where it comes from.");
        row(screen, WATCH, "Watch page", android.R.drawable.ic_menu_agenda,
                "What the apps from version 12 get under a video.");
        row(screen, DATA, "Data", android.R.drawable.ic_menu_upload,
                "Where the feeds and the video details come from.");
        row(screen, LAYOUT, "Layout", android.R.drawable.ic_menu_preferences,
                "Pivot bar layout and icon style.");
        row(screen, MODMENU, "Mod Menu", android.R.drawable.ic_menu_manage,
                "Protobuf dump of what the YouTube apps send.");
        row(screen, BLOCKED, "Blocked", android.R.drawable.ic_menu_close_clear_cancel,
                "Videos and channels you chose not to see.");
        row(screen, COUNTRIES, "Hidden countries", android.R.drawable.ic_menu_mapmode,
                "Hide channels from chosen countries.");
        row(screen, DATEFILTER, "Date filter", android.R.drawable.ic_menu_my_calendar,
                "Hide videos, channels and comments made after a date.");
        row(screen, STORAGE, "Storage", android.R.drawable.ic_menu_delete,
                "What the proxy keeps on this phone.");
    }

    /** One category of the first screen: its icon, its name and what is inside it. */
    private void row(LinearLayout screen, String id, String name, int icon, String description) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(4), dp(14), dp(4), dp(14));
        row.setClickable(true);
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        row.setOnClickListener(new OpenCategory(this, id));

        ImageView image = new ImageView(this);
        image.setImageResource(icon);
        LinearLayout.LayoutParams imageSize = new LinearLayout.LayoutParams(dp(28), dp(28));
        imageSize.rightMargin = dp(14);
        imageSize.topMargin = dp(2);
        row.addView(image, imageSize);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(name);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(17);
        texts.addView(title);
        texts.addView(hint(description));
        row.addView(texts);
        screen.addView(row);

        View line = new View(this);
        line.setBackgroundColor(0x33888888);
        screen.addView(line, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
    }

    private void blocked(LinearLayout screen) {
        BlockList.init(this);
        List<String[]> entries = BlockList.entries();
        if (entries.isEmpty()) {
            screen.addView(hint("Nothing is blocked."));
            return;
        }
        screen.addView(hint("Tap an entry to remove it, then pull to refresh in YouTube."));
        for (String[] entry : entries) {
            Button item = new Button(this);
            item.setText((entry[0].startsWith("c|") ? "Channel: " : "Video: ") + entry[1]);
            item.setOnClickListener(new Unblock(entry[0]));
            screen.addView(item);
        }
    }

    private static final class Unblock implements View.OnClickListener {
        private final String key;

        Unblock(String key) {
            this.key = key;
        }

        @Override
        public void onClick(View view) {
            BlockList.remove(key);
            view.setVisibility(View.GONE);
        }
    }

    private void countries(LinearLayout screen) {
        CountryFilter.init(this);
        hiddenCountries = new EditText(this);
        hiddenCountries.setHint("Enter country here");
        hiddenCountries.setText(config.getString(CountryFilter.KEY_LIST, ""));
        option(screen, "Countries to hide", hiddenCountries,
                "Channels whose About page names one of these countries are left out of Home, "
                        + "Search, Related, Subscriptions and comments, and their channel pages do "
                        + "not open. Type names or two-letter codes, separated by commas. A channel "
                        + "that names no country is never hidden, and your own channel is exempt. "
                        + "Each channel's country is looked up once and remembered ("
                        + CountryFilter.knownChannels() + " so far); lists look up to 40 new "
                        + "channels at a time, so the first load can be slower. Comments use only "
                        + "countries already known.");
        Button forget = new Button(this);
        forget.setText("Forget learned channel countries");
        forget.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                CountryFilter.forgetChannels();
                CountryFilter.changed();
                Toast.makeText(SettingsActivity.this, "Forgotten", Toast.LENGTH_SHORT).show();
            }
        });
        screen.addView(forget);
    }

    private void dateFilter(LinearLayout screen) {
        DateFilter.init(this);
        dateFilterOn = new CheckBox(this);
        dateFilterOn.setText("Hide everything made after the date");
        dateFilterOn.setChecked(config.getBool(DateFilter.KEY_ON, false));
        option(screen, null, dateFilterOn,
                "Videos uploaded after the date, channels created after it and comments written "
                        + "after it are left out of Home, Search, Related, channel pages and "
                        + "comments. The date itself is still shown. Your own channel is never "
                        + "filtered.");

        dateFilterDate = new EditText(this);
        dateFilterDate.setSingleLine(true);
        dateFilterDate.setHint("2019-06-30");
        dateFilterDate.setText(config.getString(DateFilter.KEY_DATE, ""));
        option(screen, "Cutoff date (year-month-day, 2006-01-01 or later)", dateFilterDate,
                "A date before 2006-01-01 makes every page, your own channel's too, answer error 400. "
                        + "Pull to refresh in YouTube after saving. YouTube often gives only \"3 years ago\" "
                        + "instead of a date: such a label is counted as exactly 3 x 365 days, so an "
                        + "item close to the date may be hidden by mistake. Items with no readable "
                        + "time are kept. A channel's creation date is read from its About page; "
                        + "feeds use the ones already seen (" + DateFilter.knownChannels()
                        + " so far), search results and channel pages look it up.");

        dateFilterMonths = new EditText(this);
        dateFilterMonths.setSingleLine(true);
        dateFilterMonths.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        dateFilterMonths.setText(String.valueOf(config.getInt(DateFilter.KEY_MONTHS, DateFilter.DEFAULT_MONTHS)));
        option(screen, "Months shown before the date", dateFilterMonths,
                "0 (the default) shows everything up to the date, comments included. A number "
                        + "such as 6 shows only that many months before the date, nothing older. Subscriptions show the newest uploads of your subscribed "
                        + "channels inside that window.");

        Button forget = new Button(this);
        forget.setText("Forget learned channel dates");
        forget.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                DateFilter.forgetChannels();
                DateFilter.changed();
                Toast.makeText(SettingsActivity.this, "Forgotten", Toast.LENGTH_SHORT).show();
            }
        });
        screen.addView(forget);
    }

    private void saveButton(LinearLayout screen) {
        Button save = new Button(this);
        save.setText("Save settings");
        save.setOnClickListener(new SaveAndClose(this));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        size.topMargin = dp(18);
        screen.addView(save, size);
    }

    // ------------------------------------------------------------------ the category pages

    private void playback(LinearLayout screen) {
        playbackModes = new RadioGroup(this);
        playbackModes.setOrientation(LinearLayout.VERTICAL);
        playbackModes.addView(radio(MODE_360P, "360p video with audio"));
        playbackModes.addView(radio(MODE_1080P, "1080p video only (no audio)"));
        playbackModes.addView(radio(MODE_AUDIO, "Audio only (highest available quality)"));
        playbackModes.addView(radio(MODE_MUX720, "720p video with audio (muxed on this phone)"));
        playbackModes.addView(radio(MODE_MUX1080,
                "1080p video with audio when the video has it (muxed on this phone)"));
        RadioButton select = radio(MODE_SELECT, "Select in app (every quality there is)");
        playbackModes.addView(select);
        option(screen, "Playback format", playbackModes,
                "One file straight from YouTube is what the old apps play best. The qualities "
                        + "above 360p are put together on this phone out of the proxy's own "
                        + "Invidious streams, unless an instance option below is on; \"Select in "
                        + "app\" lists them all and leaves the choice to the app's own quality menu.");

        youtubeStreams = new CheckBox(this);
        youtubeStreams.setText("Play from YouTube's own servers");
        youtubeStreams.setChecked(InvidiousLookup.youtubeFirst(config));
        option(screen, null, youtubeStreams,
                "YouTube is tried first; an instance switched on below is only used when that "
                        + "fails. Off: enabled instances come first.");

        boolean canUseThirdParty = InvidiousLookup.thirdPartyAllowed();
        thirdParty = new CheckBox(this);
        thirdParty.setText(canUseThirdParty ? "Use third-party Invidious instances"
                : "Use third-party Invidious instances (Android 5.1 and older only)");
        thirdParty.setChecked(InvidiousLookup.thirdParty(config));
        thirdParty.setEnabled(canUseThirdParty);
        option(screen, null, thirdParty,
                "Plays videos through public Invidious servers run by other people, who can see "
                        + "which videos are asked for. Off: the current playback system.");

        invidiousList = new EditText(this);
        invidiousList.setSingleLine(true);
        invidiousList.setHint("https://host/list.json");
        invidiousList.setText(config.getString("invidious_list_url",
                InvidiousLookup.DEFAULT_LIST_URL));
        invidiousList.setEnabled(canUseThirdParty);
        option(screen, "Third-party instance list", invidiousList,
                "A link to a JSON list of instances (its \"invidious\" field).");

        selfHost = new CheckBox(this);
        selfHost.setText("Use a self-hosted instance");
        selfHost.setChecked(config.getBool("self_host_invidious", false));
        option(screen, null, selfHost,
                "An Invidious you run yourself on a PC, a Raspberry Pi or a server. It is asked "
                        + "first for every video.");

        invidious = new EditText(this);
        invidious.setSingleLine(true);
        invidious.setHint("http://192.168.0.10:3000");
        invidious.setText(config.getString("invidious_instance", ""));
        option(screen, "Self-hosted instance address", invidious,
                "With http:// or https:// and the port.");

        Button reset = new Button(this);
        reset.setText("Reset instance");
        reset.setOnClickListener(new ResetInstance(this));
        option(screen, null, reset,
                "Removes the self-hosted address, turns that option off and forgets which "
                        + "instances were used or failed. Takes effect at once.");

        boolean canMint = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M;
        poToken = new CheckBox(this);
        poToken.setText(canMint ? "Mint a proof-of-origin token"
                : "Mint a proof-of-origin token (needs Android 6)");
        poToken.setChecked(canMint && config.getBool("po_token", true));
        poToken.setEnabled(canMint);
        option(screen, null, poToken,
                "YouTube serves only the first minute of a video to a client it cannot place. "
                        + "The token that vouches for one is made by a program of YouTube's own "
                        + "that runs in a browser, so the proxy runs it in a hidden WebView and "
                        + "sends it with the requests of the browser client. Android 6 and newer "
                        + "only. On to begin with: the links that token unlocks are signed in a "
                        + "way this proxy cannot undo yet, so it changes nothing for playback "
                        + "today, and everything else works the same without it.");

        String mode = config.getString("playback_mode", "360p");
        // Choosing in the app needs a source for the qualities above 360p: an instance, or the
        // token, with which YouTube's own streams can be read to the end again.
        InstanceWatcher watcher = new InstanceWatcher(select, playbackModes, poToken);
        select.setEnabled(watcher.possible());
        poToken.setOnCheckedChangeListener(new TokenWatcher(watcher));
        playbackModes.check(idOfMode(mode));

        audioQuality = new RadioGroup(this);
        audioQuality.setOrientation(LinearLayout.VERTICAL);
        audioQuality.addView(radio(AUDIO_HIGH, "High (best available)"));
        audioQuality.addView(radio(AUDIO_NORMAL, "Normal (~128 kbps)"));
        audioQuality.addView(radio(AUDIO_LOW, "Low (~48 kbps, saves data)"));
        audioQuality.check(idOfQuality(config.getString("audio_quality", "high")));
        option(screen, "Audio quality", audioQuality,
                "The bitrate of the audio the proxy serves for music and for background play "
                        + "(Play Music and audio-only). Higher sounds better; lower uses less "
                        + "data and starts a touch faster.");
    }

    private void watchPage(LinearLayout screen) {
        comments = new CheckBox(this);
        comments.setText("Show comments under the video");
        comments.setChecked(config.getBool("show_comments", true));
        option(screen, null, comments,
                "The comments follow the related videos, under a line of their own: the related "
                        + "videos then end after one page and scrolling on goes through the "
                        + "comments instead. Loading them makes a watch page a little slower.");

        postsFullWidth = new CheckBox(this);
        postsFullWidth.setText("Full-width community post text (trial)");
        postsFullWidth.setChecked(config.getBool("posts_full_width", false));
        option(screen, null, postsFullWidth,
                "14 and newer: the text of a channel's post is drawn in its own block under the name, "
                        + "from the left edge. Lines may appear between the parts of a post.");

        commentsTitleIcon = new CheckBox(this);
        commentsTitleIcon.setText("Comments title with icon");
        commentsTitleIcon.setChecked(config.getBool("comments_title_icon", false));
        option(screen, null, commentsTitleIcon,
                "15.33 and newer: draws \"Comments\" with the app's header, which has an icon at the "
                        + "top right. The app chooses the icon (it may be sliders) and the spacing "
                        + "differs. Off uses the plain title.");

        renderCommentImages = new CheckBox(this);
        renderCommentImages.setText("Render all GIFs and photos in comments");
        renderCommentImages.setChecked(AppVersion.current().atLeast(15, 33));
        renderCommentImages.setEnabled(false);
        option(screen, null, renderCommentImages,
                "On 15.33.34 and newer, every image-bearing comment and reply is rendered inline. "
                        + "Tapping an image opens the app's native full-screen comment image viewer.");

        captions = new CheckBox(this);
        captions.setText("Offer subtitles");
        captions.setChecked(config.getBool("show_captions", true));
        option(screen, null, captions,
                "The subtitle tracks of a video are named in the answer and served by this "
                        + "proxy, so the apps can turn them on from the player. Off means the "
                        + "player is told the video has none.");

        ryd = new CheckBox(this);
        ryd.setText("Show dislikes (Return YouTube Dislike)");
        ryd.setChecked(config.getBool("ryd_enabled", false));
        option(screen, null, ryd,
                "YouTube removed the public dislike count; this reads it back from the Return "
                        + "YouTube Dislike service and shows it on the dislike button and in the "
                        + "channel's posts. Off means the dislike count stays zero. The count is a "
                        + "community estimate, not YouTube's own number.");

        preload = new CheckBox(this);
        preload.setText("Read ahead what comes next");
        preload.setChecked(config.getBool("preload", false));
        option(screen, null, preload,
                "Guesses what will be opened next and reads it before it is asked for: the page "
                        + "and the stream of the video that follows - the next entry of a "
                        + "playlist, or the first related video - and the newest uploads of the "
                        + "channel of the video being watched. It costs a few requests in the "
                        + "background and makes the next video open at once.");

        TextView autoplay = hint("Playing the next video by itself is not a setting here: it is "
                + "the Autoplay switch of the app itself, in the \"Up next\" line above the "
                + "related videos.");
        autoplay.setPadding(0, dp(14), 0, 0);
        screen.addView(autoplay);
    }

    private void data(LinearLayout screen) {
        apiKey = new EditText(this);
        apiKey.setSingleLine(true);
        apiKey.setHint("API key (optional)");
        apiKey.setText(config.getYouTubeApiKey());
        option(screen, "YouTube Data API v3 key", apiKey,
                "Optional. With a key of your own the popular feeds come from the Data API, and "
                        + "upload descriptions and exact view counts are filled in. Without one "
                        + "everything is read from the same pages the apps would read.");

        YouTubeAuth.init(this);
        account = new Button(this);
        account.setOnClickListener(new AccountButton(this));
        option(screen, "YouTube account", account,
                "Sign in with Google's own page, inside this app; the proxy then keeps the "
                        + "session cookies youtube.com sets (on this phone only, never in the "
                        + "config or a crash report) and signs the requests it makes, so the home "
                        + "feed is your recommendations and Subscriptions shows your channels. "
                        + "Your password never passes through the proxy.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAccount();
    }

    void refreshAccount() {
        if (account != null) {
            account.setText(YouTubeAuth.signedIn()
                    ? "Sign out" + (YouTubeAuth.accountName().isEmpty() ? "" : " (" + YouTubeAuth.accountName() + ")")
                    : "Sign in to YouTube");
        }
    }

    /** Signs in (opens Google's page) or signs out, depending on the session. */
    private static final class AccountButton implements View.OnClickListener {
        private final SettingsActivity screen;

        AccountButton(SettingsActivity screen) {
            this.screen = screen;
        }

        @Override
        public void onClick(View view) {
            if (YouTubeAuth.signedIn()) {
                YouTubeAuth.signOut();
                android.webkit.CookieSyncManager.createInstance(screen);
                android.webkit.CookieManager.getInstance().removeAllCookie();
                screen.refreshAccount();
                Toast.makeText(screen, "Signed out of YouTube", Toast.LENGTH_SHORT).show();
            } else {
                screen.startActivity(new Intent(screen, LoginActivity.class));
            }
        }
    }

    private void storage(LinearLayout screen) {
        Button clear = new Button(this);
        clear.setText("Clear cache");
        clear.setOnClickListener(new ClearCache(this, clear));
        option(screen, null, clear,
                "Forgets the feeds, videos, search results, comments and playback links kept "
                        + "here, and what was searched for, which the home feed is built out of. "
                        + "Use it when something shows outdated or broken data; the settings are "
                        + "kept and the next request simply asks YouTube again.");

        Button export = new Button(this);
        export.setText("Export sign-in data and settings");
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startExport();
            }
        });
        option(screen, null, export,
                "Saves the account's sign-in data and the app settings as one file, in the place "
                        + "you choose. The file holds the login cookies: keep it private, like a password.");

        Button importButton = new Button(this);
        importButton.setText("Import sign-in data and settings");
        importButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startImport();
            }
        });
        option(screen, null, importButton,
                "Loads a file made by the export above: it replaces the saved sign-in and the "
                        + "settings. Restart the YouTube app afterwards so it asks the proxy again.");
    }

    private static final int REQUEST_EXPORT = 41;
    private static final int REQUEST_IMPORT = 42;

    /** Android 4.4+ lets the person pick any folder; older phones ask for a path instead. */
    private void startExport() {
        if (android.os.Build.VERSION.SDK_INT >= 19) {
            Intent intent = new Intent("android.intent.action.CREATE_DOCUMENT");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, DataExport.FILE_NAME);
            try {
                startActivityForResult(intent, REQUEST_EXPORT);
                return;
            } catch (Exception e) {
                // No file picker on this phone: ask for a path below.
            }
        }
        final EditText path = new EditText(this);
        path.setSingleLine(true);
        path.setText(new java.io.File(android.os.Environment.getExternalStorageDirectory(),
                DataExport.FILE_NAME).getPath());
        new android.app.AlertDialog.Builder(this)
                .setTitle("Export to")
                .setView(path)
                .setPositiveButton("Export", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            writeExport(new java.io.FileOutputStream(path.getText().toString().trim()));
                        } catch (java.io.IOException e) {
                            toastExport(false, e.getMessage());
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startImport() {
        if (android.os.Build.VERSION.SDK_INT >= 19) {
            Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            try {
                startActivityForResult(intent, REQUEST_IMPORT);
                return;
            } catch (Exception e) {
                // No file picker on this phone: ask for a path below.
            }
        }
        final EditText path = new EditText(this);
        path.setSingleLine(true);
        path.setText(new java.io.File(android.os.Environment.getExternalStorageDirectory(),
                DataExport.FILE_NAME).getPath());
        new android.app.AlertDialog.Builder(this)
                .setTitle("Import from")
                .setView(path)
                .setPositiveButton("Import", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            readImport(new java.io.FileInputStream(path.getText().toString().trim()));
                        } catch (java.io.IOException e) {
                            toastImport(null, e.getMessage());
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void readImport(java.io.InputStream in) {
        try {
            if (in == null) throw new java.io.IOException("Could not open the file");
            toastImport(DataExport.importFrom(this, in), null);
        } catch (java.io.IOException e) {
            toastImport(null, e.getMessage());
        }
    }

    private void toastImport(String restored, String error) {
        android.widget.Toast.makeText(this, restored != null ? "Imported " + restored
                : "Import failed: " + error, android.widget.Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQUEST_IMPORT) {
            try {
                readImport(getContentResolver().openInputStream(data.getData()));
            } catch (java.io.IOException e) {
                toastImport(null, e.getMessage());
            }
            return;
        }
        if (requestCode != REQUEST_EXPORT) return;
        try {
            writeExport(getContentResolver().openOutputStream(data.getData()));
        } catch (java.io.IOException e) {
            toastExport(false, e.getMessage());
        }
    }

    private void writeExport(java.io.OutputStream out) {
        try {
            if (out == null) throw new java.io.IOException("Could not open the file");
            DataExport.write(this, out);
            toastExport(true, null);
        } catch (java.io.IOException e) {
            toastExport(false, e.getMessage());
        }
    }

    private void toastExport(boolean ok, String error) {
        android.widget.Toast.makeText(this, ok ? "Exported" : "Export failed: " + error,
                android.widget.Toast.LENGTH_LONG).show();
    }

    private static final String[] CREATE_LABEL_NAMES = {"No title field (default)", "Empty text", "One space", "\"Create\""};
    private static final String[] CREATE_LABEL_VALUES = {"none", "empty", "space", "create"};
    private static final String[] CREATE_ICON_NAMES = {"Creation tab large (734, default)", "Creation tab (730)", "Creation entry (405)", "Creation entry v2 (650)", "Add circle outline (732)", "Add circle (300)", "Video camera (295)"};
    private static final String[] CREATE_ICON_VALUES = {"734", "730", "405", "650", "732", "300", "295"};
    private static final String[] CREATE_DEST_NAMES = {"FEupload + upload flag (default)", "FEuploads", "FEuploads + upload flag", "FEuploads, id pivot-creation (21.04)"};
    private static final String[] CREATE_DEST_VALUES = {"upload", "uploads", "uploads_flag", "uploads_creation"};

    private static final String[] HEADER_NAMES = {"Title header 138681548 (default)", "Header 50434392", "Header 184740635", "Header 195013039", "Header 194605894"};
    private static final String[] HEADER_VALUES = {"138681548", "50434392", "184740635", "195013039", "194605894"};

    private Spinner dropdown(String[] names, String[] values, String current) {
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, names));
        for (int i = 0; i < values.length; i++) if (values[i].equals(current)) spinner.setSelection(i);
        return spinner;
    }

    private void modMenu(LinearLayout screen) {
        dumpProtobufs = new CheckBox(this);
        dumpProtobufs.setText("Protobuf dump support");
        dumpProtobufs.setChecked(config.getBool("dump_protobufs", false));
        option(screen, null, dumpProtobufs, "Saves every request the YouTube app sends to a path the proxy serves, as .pb with the headers in a .txt (authorization and cookies hidden), in Android/data/<this app>/files/dump/.");
        dumpForce = new CheckBox(this);
        dumpForce.setText("Force dump");
        dumpForce.setChecked(config.getBool("dump_force", false));
        option(screen, null, dumpForce, "Also saves requests sent to paths the proxy does not handle (these get a 404), so nothing the app sends is missed. The Client Patcher app can switch both on.");
    }

    private void layout(LinearLayout screen) {
        newLayout = new CheckBox(this);
        newLayout.setText("Enable new layout (15.33; 16.x/17.x use it automatically)");
        newLayout.setChecked(config.getBool("new_layout", false));
        option(screen, null, newLayout,
                "Uses newer icon artwork (yt_outline / yt_fill), places the upload (+) button in the pivot bar between Explore and Subscriptions, and uses red active styling on light mode.");

        swapShorts = new CheckBox(this);
        swapShorts.setText("Swap Shorts with Explore");
        swapShorts.setChecked(config.getBool("swap_shorts_explore", false));
        option(screen, null, swapShorts, "Replaces Shorts with Explore in the bottom pivot bar, and vice versa.");

        pivotCreate = new CheckBox(this);
        pivotCreate.setText("Add the create button to the pivot bar");
        pivotCreate.setChecked(config.getBool("pivot_create", false));
        option(screen, null, pivotCreate, "15.33.34, signed in: puts a + button in the bottom bar and removes the create icon from the top bar. Restart YouTube twice after changing it.");

        shortsShelf = new CheckBox(this);
        shortsShelf.setText("Shorts shelves");
        shortsShelf.setChecked(config.getBool("shorts_shelf", true));
        option(screen, null, shortsShelf, "16.01 and newer: a row of Shorts on Home, Subscriptions, Search and the watch page. Refresh the page after changing it.");

        headerCreate = new CheckBox(this);
        headerCreate.setText("Enable create button on header");
        headerCreate.setChecked(config.getBool("header_create", false));
        option(screen, null, headerCreate, "Moves the create button from the bottom pivot bar to the top header bar with the video camera icon. When off, the Create (+) tab is on the bottom bar (signed in, 16.x/17.x) and the three dropdowns below apply.");

        // Create (+) tab on the bottom bar: each dropdown tests one assumption about how the app draws it.
        createLabel = dropdown(CREATE_LABEL_NAMES, CREATE_LABEL_VALUES, config.getString("create_label", "none"));
        option(screen, "Create tab label", createLabel,
                "No title field (default): the title field is omitted so the icon centers vertically in the pivot bar (Image 2). Empty text, space, or Create for comparison.");
        createIcon = dropdown(CREATE_ICON_NAMES, CREATE_ICON_VALUES, config.getString("create_icon", "734"));
        option(screen, "Create tab icon", createIcon,
                "Assumption: the large icon (734) is a bigger drawable that fills the tab height. Try the others to compare the size.");
        createDest = dropdown(CREATE_DEST_NAMES, CREATE_DEST_VALUES, config.getString("create_dest", "upload"));
        option(screen, "Create tab destination / id", createDest,
                "Not used from 15.33 up: the + opens the Create sheet. FEupload with the upload flag is what 16.x/17.x used before. FEuploads and the id pivot-creation are what YouTube 21.04.223 sends. Needs the YouTube app to refresh its guide: clear its data or restart it twice.");

        // Debug: which header type the comments / description panel is sent with (16.x client has five).
        commentsHeader = dropdown(HEADER_NAMES, HEADER_VALUES, config.getString("comments_header_type", "138681548"));
        option(screen, "Debug: comments panel header", commentsHeader,
                "Header type of the Comments panel (the draggable bar). Each carries the same title/count. Other types may draw differently or crash the app: if so go back to the default. Save, force-stop YouTube and reopen a video.");
        descHeader = dropdown(HEADER_NAMES, HEADER_VALUES, config.getString("desc_header_type", "138681548"));
        option(screen, "Debug: description panel header", descHeader,
                "Same choice for the Description panel.");

        subsShelf = new CheckBox(this);
        subsShelf.setText("Experimental: Subscriptions channels as a grid (15.33+)");
        subsShelf.setChecked(config.getBool("subs_channel_shelf", false));
        option(screen, null, subsShelf, "On: the channels above the Subscriptions feed are a grid of round channel pictures with the name under each (proxy-drawn pictures), not the app's own channel bar. Off: the app's own channel bar. Save, then reload Subscriptions.");

        darkTheme = new CheckBox(this);
        darkTheme.setText("Dark theme icon colors");
        darkTheme.setChecked(config.getBool("dark_theme", false));
        option(screen, null, darkTheme, "Makes proxy-drawn icons white in dark mode and black in light theme.");

        lightCommentsText = new CheckBox(this);
        lightCommentsText.setText("Light comments text (dark theme)");
        lightCommentsText.setChecked(config.getBool("comments_light_text", true));
        option(screen, null, lightCommentsText, "Light grey comments title and preview under the video. Turn off if you use the light theme.");
        commentsFollowTheme = new CheckBox(this);
        commentsFollowTheme.setText("Comment preview follows app theme (15.x-17.x)");
        commentsFollowTheme.setChecked(config.getBool("comments_follow_theme", true));
        option(screen, null, commentsFollowTheme, "Comment preview text uses the app's own light or dark colour. Overrides the light comments text option on these versions.");

        creatorHeart = new CheckBox(this);
        creatorHeart.setText("Creator heart on comments (17.x)");
        creatorHeart.setChecked(config.getBool("comments_creator_heart", true));
        option(screen, null, creatorHeart, "Shows the heart with the creator's picture next to the reply icon on hearted comments. Not tested on a device; turn off if comments stop loading.");

        ownButtonStyle = new EditText(this);
        ownButtonStyle.setSingleLine(true);
        ownButtonStyle.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        ownButtonStyle.setText(String.valueOf(config.getInt("own_button_style", 20)));
        option(screen, "Debug: own-channel button style (0-38)", ownButtonStyle,
                "Style number used by EDIT CHANNEL and MANAGE VIDEOS. Save, then reopen your channel page.");

        styleFinder = new EditText(this);
        styleFinder.setSingleLine(true);
        styleFinder.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        styleFinder.setText(String.valueOf(config.getInt("style_finder_page", 0)));
        option(screen, "Debug: style finder page (0 = off, 1-3)", styleFinder,
                "1 shows buttons STYLE 0-12 on your channel page, 2 shows 13-25, 3 shows 26-38. Find the one with the blue outline, set its number above, and set this back to 0.");
    }

    // ------------------------------------------------------------------ saving

    /** Writes the settings of the page that is open; false when the file could not be written. */
    private static int parseInt(String text, int def, int min, int max) {
        try {
            int v = Integer.parseInt(text.trim());
            return v < min ? min : (v > max ? max : v);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    boolean apply() {
        if (DATA.equals(category)) config.setYouTubeApiKey(apiKey.getText().toString());
        if (MODMENU.equals(category)) {
            config.setBool("dump_protobufs", dumpProtobufs.isChecked());
            config.setBool("dump_force", dumpForce.isChecked());
        }
        if (WATCH.equals(category)) {
            config.setBool("show_comments", comments.isChecked());
            config.setBool("posts_full_width", postsFullWidth.isChecked());
            config.setBool("comments_title_icon", commentsTitleIcon.isChecked());
            config.setBool("show_captions", captions.isChecked());
            config.setBool("ryd_enabled", ryd.isChecked());
            config.setBool("preload", preload.isChecked());
        }
        if (LAYOUT.equals(category)) {
            config.setBool("new_layout", newLayout.isChecked());
            config.setBool("swap_shorts_explore", swapShorts.isChecked());
            config.setBool("shorts_shelf", shortsShelf.isChecked());
            config.setBool("header_create", headerCreate.isChecked());
            config.setBool("pivot_create", pivotCreate.isChecked());
            config.setString("create_label", CREATE_LABEL_VALUES[createLabel.getSelectedItemPosition()]);
            config.setString("create_icon", CREATE_ICON_VALUES[createIcon.getSelectedItemPosition()]);
            config.setString("create_dest", CREATE_DEST_VALUES[createDest.getSelectedItemPosition()]);
            config.setString("comments_header_type", HEADER_VALUES[commentsHeader.getSelectedItemPosition()]);
            config.setString("desc_header_type", HEADER_VALUES[descHeader.getSelectedItemPosition()]);
            config.setBool("subs_channel_shelf", subsShelf.isChecked());
            config.setBool("dark_theme", darkTheme.isChecked());
            config.setBool("comments_light_text", lightCommentsText.isChecked());
            config.setBool("comments_follow_theme", commentsFollowTheme.isChecked());
            config.setBool("comments_creator_heart", creatorHeart.isChecked());
            config.setInt("own_button_style", parseInt(ownButtonStyle.getText().toString(), 20, 0, 38));
            config.setInt("style_finder_page", parseInt(styleFinder.getText().toString(), 0, 0, 3));
        }
        if (COUNTRIES.equals(category)) {
            String list = hiddenCountries.getText().toString().trim();
            String old = config.getString(CountryFilter.KEY_LIST, "");
            config.setString(CountryFilter.KEY_LIST, list);
            if (!old.equals(list)) CountryFilter.changed();
        }
        if (DATEFILTER.equals(category)) {
            String before = config.getString(DateFilter.KEY_DATE, "") + "|" + config.getBool(DateFilter.KEY_ON, false)
                    + "|" + config.getInt(DateFilter.KEY_MONTHS, DateFilter.DEFAULT_MONTHS);
            int months = DateFilter.DEFAULT_MONTHS;
            try {
                String typedMonths = dateFilterMonths.getText().toString().trim();
                if (!typedMonths.isEmpty()) months = Math.max(0, Math.min(600, Integer.parseInt(typedMonths)));
            } catch (NumberFormatException e) {
                months = DateFilter.DEFAULT_MONTHS;
            }
            config.setInt(DateFilter.KEY_MONTHS, months);
            String typed = dateFilterDate.getText().toString().trim();
            String day = DateFilter.normalizeDay(typed);
            boolean on = dateFilterOn.isChecked();
            if (day == null && !typed.isEmpty()) {
                Toast.makeText(this, "Date not understood: use year-month-day, like 2019-06-30",
                        Toast.LENGTH_LONG).show();
                on = false;
            }
            if (day == null) on = false;
            if (day != null && on && DateFilter.parseDay(day) < DateFilter.MINIMUM_MS) {
                Toast.makeText(this, "The earliest date is 2006-01-01: with an earlier one every page "
                        + "answers error 400", Toast.LENGTH_LONG).show();
            }
            config.setString(DateFilter.KEY_DATE, day == null ? "" : day);
            config.setBool(DateFilter.KEY_ON, on);
            String after = config.getString(DateFilter.KEY_DATE, "") + "|" + on + "|" + months;
            if (!before.equals(after)) DateFilter.changed();
        }
        if (PLAYBACK.equals(category)) {
            config.setBool("po_token", poToken.isChecked());
            config.setString("invidious_instance", invidious.getText().toString().trim());
            config.setBool("youtube_streams", youtubeStreams.isChecked());
            config.setBool("self_host_invidious", selfHost.isChecked());
            if (InvidiousLookup.thirdPartyAllowed()) {
                config.setBool("third_party_invidious", thirdParty.isChecked());
                config.setString("invidious_list_url", invidiousList.getText().toString().trim());
            }
            InvidiousLookup.reset();
            String mode = modeOfId(playbackModes.getCheckedRadioButtonId());
            config.setString("playback_mode", mode);
            config.setString("audio_quality", qualityOfId(audioQuality.getCheckedRadioButtonId()));
        }
        try {
            config.save();
            return true;
        } catch (java.io.IOException e) {
            Toast.makeText(this, "Could not save the settings", Toast.LENGTH_LONG).show();
            return false;
        }
    }

    void resetInstance() {
        selfHost.setChecked(false);
        invidious.setText("");
        config.setBool("self_host_invidious", false);
        config.setString("invidious_instance", "");
        try {
            config.save();
        } catch (java.io.IOException e) {
            Toast.makeText(this, "Could not save the settings", Toast.LENGTH_LONG).show();
            return;
        }
        InvidiousLookup.reset();
        Toast.makeText(this, "Instance reset", Toast.LENGTH_SHORT).show();
    }

    void clearCache(Button button) {
        button.setEnabled(false);
        button.setText("Clearing cache...");
        new Thread(new ClearCacheTask(this, button), "clear-cache").start();
    }

    private static String modeOfId(int id) {
        switch (id) {
            case MODE_1080P: return "video1080";
            case MODE_AUDIO: return "audio";
            case MODE_MUX720: return "mux720";
            case MODE_MUX1080: return "mux1080";
            case MODE_SELECT: return "select";
            default: return "360p";
        }
    }

    private static int idOfMode(String mode) {
        if ("video1080".equals(mode)) return MODE_1080P;
        if ("audio".equals(mode)) return MODE_AUDIO;
        if ("mux720".equals(mode)) return MODE_MUX720;
        if ("mux1080".equals(mode)) return MODE_MUX1080;
        if ("select".equals(mode)) return MODE_SELECT;
        return MODE_360P;
    }

    private static String qualityOfId(int id) {
        if (id == AUDIO_NORMAL) return "normal";
        if (id == AUDIO_LOW) return "low";
        return "high";
    }

    private static int idOfQuality(String quality) {
        if ("normal".equals(quality)) return AUDIO_NORMAL;
        if ("low".equals(quality)) return AUDIO_LOW;
        return AUDIO_HIGH;
    }

    // ------------------------------------------------------------------ the pieces of a page

    /** One option: its name, the thing itself, and a line under it saying what it does. */
    private void option(LinearLayout screen, String name, View control, String description) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(10), 0, dp(6));
        if (name != null) {
            TextView label = new TextView(this);
            label.setText(name);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            box.addView(label);
        }
        box.addView(control);
        box.addView(hint(description));
        screen.addView(box);
    }

    private TextView hint(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(13);
        // Grey enough to read as a note on a light and on a dark screen alike.
        view.setTextColor(0xFF888888);
        return view;
    }

    private RadioButton radio(int id, String text) {
        RadioButton button = new RadioButton(this);
        button.setId(id);
        button.setText(text);
        return button;
    }

    private int dp(int value) {
        return (int) (value * density + 0.5f);
    }
}
