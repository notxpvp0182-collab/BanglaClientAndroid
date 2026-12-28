package com.banglaclient.app.fragments;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;

import com.banglaclient.app.contracts.OpenDocumentWithExtension;
import androidx.activity.result.ActivityResultLauncher;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import androidx.activity.result.contract.ActivityResultContracts;
import com.banglaclient.app.authenticator.accounts.SkinHeadRenderer;
import com.banglaclient.app.modding.modpacks.api.CommonApi;
import com.banglaclient.app.modding.modpacks.api.ModpackApi;
import com.banglaclient.app.modding.modpacks.models.*;
import com.banglaclient.app.ui.*;
import java.io.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.banglaclient.app.*;
import com.banglaclient.app.authenticator.accounts.Account;
import com.banglaclient.app.authenticator.accounts.Accounts;
import com.banglaclient.app.extra.ExtraConstants;
import com.banglaclient.app.extra.ExtraCore;
import com.banglaclient.app.instances.Instance;
import com.banglaclient.app.instances.Instances;
import com.banglaclient.app.modding.fabric.FabricVersion;
import com.banglaclient.app.modding.fabric.FabriclikeUtils;
import com.banglaclient.app.prefs.screens.LauncherPreferenceFragment;

import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The launcher shell: top tabs for Home, Instances, Browse, Accounts and Settings. */
public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";
    private static final String[] TABS = {"Home", "Profiles", "Browse", "Accounts", "Style", "Settings"};
    private static final int BG = 0xFF090A0E;
    private static int CARD = 0x80141620, LINE = 0x99353949,
            WHITE = 0xFFF4F4F6, GREY = 0xFF9A9CA8;
    private static final ExecutorService IO = Executors.newFixedThreadPool(4);
    private static final LruCache<String, Bitmap> ICONS = new LruCache<>(60);
    private static int sTab, sKind;
    private static boolean sCurse;

    private final ActivityResultLauncher<Object> jarPicker =
            registerForActivityResult(new OpenDocumentWithExtension("jar"), data -> {
                if (data != null) Tools.launchModInstaller(requireContext(), data);
            });
    private Picked mPicked;
    private final ActivityResultLauncher<String> filePicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null && mPicked != null) mPicked.use(uri);
            });
    private LinearLayout mContent, mTabs;
    private int mSearchSerial;

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        boolean light = BcStyle.light();
        CARD = light ? 0xB3FFFFFF : 0x80141620;
        LINE = light ? 0xCCD5D8E2 : 0x99353949;
        WHITE = light ? 0xFF14151A : 0xFFF4F4F6;
        GREY = light ? 0xFF50535F : 0xFF9A9CA8;
        LinearLayout root = (LinearLayout) view;
        root.removeAllViews();
        LinearLayout bar = row();
        bar.setPadding(dp(12), dp(6), dp(12), dp(6));
        ImageView logo = new ImageView(getContext());
        logo.setImageResource(R.drawable.bc_logo);
        bar.addView(logo, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView brand = text("  Bangla Client", 15, WHITE);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        mTabs = row();
        HorizontalScrollView tabScroll = new HorizontalScrollView(getContext());
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.addView(mTabs);
        bar.addView(tabScroll, new LinearLayout.LayoutParams(-2, -2));
        root.addView(bar);
        mContent = column();
        mContent.setPadding(dp(16), dp(4), dp(16), dp(8));
        root.addView(mContent, new LinearLayout.LayoutParams(-1, 0, 1));
        mNav = row();
        mNav.setBackground(BcStyle.panel(requireContext(), false));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, dp(48));
        np.setMargins(dp(8), 0, dp(8), dp(8));
        root.addView(mNav, np);
    }

    @Override
    public void onResume() {
        super.onResume();
        show(sTab);
    }

    private LinearLayout mNav;

    private void nav(int tab) {
        String[] names = {"Home", "Browse", "Accounts", "More"};
        int[] icons = {R.drawable.bc_nav_home, R.drawable.bc_nav_browse, R.drawable.bc_nav_accounts, R.drawable.bc_nav_more};
        int[] targets = {0, 2, 3, 4};
        mNav.removeAllViews();
        for (int n = 0; n < 4; n++) {
            final int target = targets[n];
            TextView t = text(names[n], 10, tab == target ? BcStyle.accent() : GREY);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(4), 0, 0);
            t.setCompoundDrawablesWithIntrinsicBounds(0, icons[n], 0, 0);
            t.getCompoundDrawables()[1].mutate().setTint(tab == target ? BcStyle.accent() : GREY);
            t.setOnClickListener(v -> show(target));
            mNav.addView(t, new LinearLayout.LayoutParams(0, -1, 1));
            BcAnim.press(t);
        }
    }

    private void show(int tab) {
        sTab = tab;
        mTabs.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            mTabs.addView(chip(TABS[i], i == tab, () -> show(index)));
        }
        nav(tab);
        mContent.removeAllViews();
        mSearchSerial++;
        try {
            if (tab == 0) home();
            else if (tab == 1) instances();
            else if (tab == 2) browse();
            else if (tab == 3) accounts();
            else if (tab == 4) style();
            else settings();
            int[] anim = {BcAnim.RISE, BcAnim.SCALE, BcAnim.FROM_RIGHT, BcAnim.DROP, BcAnim.FROM_LEFT, BcAnim.FADE};
            BcAnim.enter(mContent, anim[tab], 0);
        } catch (Exception e) {
            Tools.showError(requireContext(), e);
        }
    }

    // Home

    private void home() throws Exception {
        Instances.loadDisplay();
        Instance i = Instances.loadSelectedInstance();
        Account account = Accounts.getCurrent();
        mContent.setGravity(Gravity.BOTTOM);
        if (i != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("1\\.\\d+(\\.\\d+)?").matcher(i.versionId);
            String version = null;
            while (m.find()) version = m.group();
            if (version != null) {
                BcStyle.prefs().edit().putString("bc_mcver", version).apply();
                ((LauncherActivity) requireActivity()).refreshBackground();
            }
        }
        android.text.SpannableString brand = new android.text.SpannableString("BanglaClient");
        brand.setSpan(new android.text.style.ForegroundColorSpan(BcStyle.accent()), 6, 12, 0);
        TextView title = text("", 34, WHITE);
        title.setText(brand);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setShadowLayer(10, 0, 3, 0xCC000000);
        mContent.addView(title);

        String host = "play.banglasmp.net";
        TextView online = chip("Checking " + host, false, () -> {
            ((android.content.ClipboardManager) requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(android.content.ClipData.newPlainText("IP", host));
            android.widget.Toast.makeText(requireContext(), "IP copied", android.widget.Toast.LENGTH_SHORT).show();
        });
        mContent.addView(online);
        IO.execute(() -> {
            String count = com.banglaclient.app.ui.BcMojang.players(host);
            online.post(() -> online.setText(count == null ? "Bangla SMP unreachable" : "●  " + count + " players online"));
        });

        TextView play = button("▶   Launch Game", (BcStyle.accent() & 0x00FFFFFF) | 0xCC000000, WHITE,
                () -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
        play.setTextSize(18);
        play.setTypeface(Typeface.DEFAULT_BOLD);
        play.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(52)));
        mContent.addView(play);

        LinearLayout panel = card(false);
        LinearLayout labels = column();
        labels.addView(text(i == null ? "No instance yet" : name(i), 15, WHITE));
        labels.addView(text(i == null ? "Create one to start" : i.versionId + " · " + BcContent.loader(i), 11, GREY));
        panel.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(text(account == null ? "No account" : account.username, 12, GREY));
        mContent.addView(panel);

        LinearLayout actions = row();
        String[] names = {"Mods", "Settings", "Share log", "Tools"};
        Runnable[] runs = {() -> { if (i != null) manage(i, 0); else show(1); }, () -> show(5),
                () -> Tools.shareLog(requireContext()), this::more};
        for (int n = 0; n < 4; n++) {
            TextView t = chip(names[n], false, runs[n]);
            t.setBackground(BcStyle.panel(requireContext(), false));
            t.setTextColor(WHITE);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(42), 1);
            p.setMargins(dp(3), dp(3), dp(3), dp(3));
            actions.addView(t, p);
        }
        mContent.addView(actions);
    }

    private void more() {
        String[] items = {"Custom controls", "Run a .jar installer", "Open game folder"};
        dialog("Tools").setItems(items, (d, w) -> {
            if (w == 0) startActivity(new android.content.Intent(requireContext(), CustomControlsActivity.class));
            else if (w == 1) jarPicker.launch(null);
            else {
                Instance i = Instances.loadSelectedInstance();
                if (i != null) Tools.openPath(requireContext(), i.getGameDirectory(), false);
            }
        }).show();
    }

    // Instances

    private void instances() throws Exception {
        Instances.loadDisplay();
        LinearLayout head = row();
        head.addView(text("Profiles", 24, WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(button("+ New instance", BcStyle.accent(), 0xFF06210F, () -> createDialog(null)));
        mContent.addView(head);
        Instance selected = Instances.loadSelectedInstance();
        LinearLayout list = list();
        LinearLayout line = null;
        int n = 0;
        for (Instance i : Instances.loadAllInstances()) {
            if (n % 4 == 0) list.addView(line = row());
            boolean active = selected != null && name(selected).equals(name(i))
                    && String.valueOf(selected.versionId).equals(String.valueOf(i.versionId));
            View card = profile(i, active);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(112), 1);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(card, p);
            BcAnim.enter(card, BcAnim.SCALE, 45L * n++);
        }
        while (line != null && line.getChildCount() < 4)
            line.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));
    }

    private View profile(Instance i, boolean active) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("1\\.\\d+(\\.\\d+)?").matcher(String.valueOf(i.versionId));
        String found = null;
        while (m.find()) found = m.group();
        final String version = found;

        android.widget.FrameLayout card = new android.widget.FrameLayout(requireContext());
        card.setBackground(shape(CARD, 0));
        card.setClipToOutline(true);
        ImageView art = new ImageView(getContext());
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        java.io.File cached = version == null ? null : com.banglaclient.app.ui.BcMojang.file(version);
        try (InputStream in = cached != null && cached.isFile() ? new java.io.FileInputStream(cached)
                : requireContext().getAssets().open("backgrounds/overworld.webp")) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            art.setImageBitmap(BitmapFactory.decodeStream(in, null, o));
        } catch (Exception ignored) {
            // The glass card shows through
        }
        card.addView(art, new android.widget.FrameLayout.LayoutParams(-1, -1));

        TextView label = text(name(i) + "\n" + i.versionId + "   ▶", 12, 0xFFFFFFFF);
        label.setPadding(dp(8), dp(4), dp(8), dp(4));
        label.setBackgroundColor(0xB3101218);
        label.setMaxLines(2);
        card.addView(label, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        if (active) {
            GradientDrawable ring = shape(0, 0);
            ring.setStroke(dp(2), BcStyle.accent());
            card.setForeground(ring);
        }
        label.setOnClickListener(v -> {
            Instances.setSelectedInstance(i);
            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
        });
        card.setOnClickListener(v -> {
            Instances.setSelectedInstance(i);
            if (version != null && !com.banglaclient.app.ui.BcMojang.file(version).isFile()) {
                toast("Getting the " + version + " background");
                com.banglaclient.app.ui.BcMojang.fetch(version, () -> card.post(() -> {
                    if (isAdded() && sTab == 1) show(1);
                }));
            }
            show(1);
        });
        card.setOnLongClickListener(v -> {
            String[] items = {"Content", "Open folder", "Edit", "Delete"};
            dialog(name(i)).setItems(items, (d, w) -> {
                if (w == 0) manage(i, 0);
                else if (w == 1) Tools.openPath(requireContext(), i.getGameDirectory(), false);
                else if (w == 2) {
                    Instances.setSelectedInstance(i);
                    Tools.swapFragment(requireActivity(), InstanceEditorFragment.class, InstanceEditorFragment.TAG, null);
                } else confirm("Delete " + name(i) + "?", () -> {
                    try {
                        Instances.removeInstance(i);
                    } catch (Exception e) {
                        toast(e.getMessage());
                    }
                    show(1);
                });
            }).show();
            return true;
        });
        BcAnim.press(card);
        return card;
    }

    private List<String> releases() {
        List<String> result = new ArrayList<>();
        JVersionList table = (JVersionList) ExtraCore.getValue(ExtraConstants.RELEASE_TABLE);
        if (table != null && table.versions != null)
            for (JVersionList.Version v : table.versions)
                if ("release".equals(v.type)) result.add(v.id);
        return result;
    }

    private void createDialog(@Nullable Runnable after) {
        List<String> versions = releases();
        if (versions.isEmpty()) {
            toast("Version list is still loading. Check your internet and try again.");
            return;
        }
        LinearLayout form = column();
        form.setPadding(dp(20), dp(8), dp(20), 0);
        EditText nameInput = new EditText(getContext());
        nameInput.setHint("Instance name");
        nameInput.setSingleLine();
        Spinner version = spinner(versions);
        Spinner loader = spinner(Arrays.asList("Fabric", "Quilt", "Vanilla", "Forge / NeoForge / OptiFine"));
        form.addView(nameInput);
        form.addView(version);
        form.addView(loader);
        dialog("New instance").setView(form).setNegativeButton("Cancel", null).setPositiveButton("Create", (d, w) -> {
            int type = loader.getSelectedItemPosition();
            if (type == 3) {
                Tools.swapFragment(requireActivity(), ProfileTypeSelectFragment.class, ProfileTypeSelectFragment.TAG, null);
                return;
            }
            String mc = (String) version.getSelectedItem();
            String label = nameInput.getText().toString().trim();
            toast("Creating instance…");
            background(() -> {
                String id = mc;
                if (type < 2) {
                    FabriclikeUtils utils = type == 0 ? FabriclikeUtils.FABRIC_UTILS : FabriclikeUtils.QUILT_UTILS;
                    FabricVersion[] loaders = utils.downloadLoaderVersions(mc);
                    if (loaders == null || loaders.length == 0) throw new Exception("No loader for " + mc);
                    FabricVersion pick = loaders[0];
                    for (FabricVersion f : loaders)
                        if (f.stable) {
                            pick = f;
                            break;
                        }
                    id = utils.install(mc, pick.version);
                    if (id == null) throw new Exception("Loader install failed");
                }
                String versionId = id;
                Instance created = Instances.createInstance(i -> {
                    i.name = label.isEmpty() ? mc + " " + (type == 0 ? "Fabric" : type == 1 ? "Quilt" : "Vanilla") : label;
                    i.icon = type == 0 ? "fabric" : type == 1 ? "quilt" : null;
                    i.versionId = versionId;
                    i.sharedData = false;
                }, null);
                Instances.setSelectedInstance(created);
            }, () -> {
                toast("Instance created");
                if (after != null) after.run();
                else show(sTab);
            });
        }).show();
    }

    // Installed content

    private void manage(Instance instance, int kind) {
        File dir = BcContent.dir(instance, kind);
        LinearLayout body = column();
        body.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout kinds = row();
        body.addView(kinds);
        ScrollView scroll = new ScrollView(getContext());
        LinearLayout list = column();
        scroll.addView(list);
        body.addView(scroll);
        AlertDialog dialog = dialog(name(instance)).setView(body)
                .setNeutralButton("Open folder", (d, w) -> {
                    if (dir.isDirectory() || dir.mkdirs()) Tools.openPath(requireContext(), dir, false);
                })
                .setPositiveButton("Close", null).create();
        for (int k = 0; k < 3; k++) {
            final int next = k;
            kinds.addView(chip(BcContent.KIND_NAMES[k], k == kind, () -> {
                dialog.dismiss();
                manage(instance, next);
            }));
        }
        File[] files = dir.listFiles(f -> f.isFile() && !f.getName().endsWith(".part"));
        if (files == null || files.length == 0) list.addView(text("\nNothing installed yet. Use the Browse tab.", 13, GREY));
        else {
            Arrays.sort(files);
            for (File f : files) list.addView(fileRow(f));
        }
        dialog.show();
    }

    private View fileRow(File file) {
        final File[] current = {file};
        LinearLayout card = card(false);
        ImageView icon = icon(file.getPath() + file.lastModified(), () -> BcContent.icon(file));
        card.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView label = text("  " + file.getName().replace(".disabled", ""), 13, WHITE);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        card.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        Switch toggle = new Switch(getContext());
        toggle.setChecked(!file.getName().endsWith(".disabled"));
        toggle.setOnCheckedChangeListener((v, on) -> {
            File from = current[0];
            String base = from.getName().replace(".disabled", "");
            File to = new File(from.getParentFile(), on ? base : base + ".disabled");
            if (from.renameTo(to)) current[0] = to;
            else toast("Could not change this file");
        });
        card.addView(toggle);
        card.addView(chip("✕", false, () -> confirm("Delete this file?", () -> {
            if (current[0].delete()) card.setVisibility(View.GONE);
        })));
        return card;
    }

    // Browse

    private void browse() {
        mContent.addView(text("Browse", 24, WHITE));
        mContent.addView(text("Discover and install content for your game.", 11, GREY));
        LinearLayout filters = row();
        for (int k = 0; k < 4; k++) {
            final int kind = k;
            filters.addView(chip(k == 3 ? "Modpacks" : BcContent.KIND_NAMES[k], k == sKind, () -> {
                sKind = kind;
                BcContent.category = "";
                mTicked.clear();
                show(2);
            }));
        }
        filters.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));
        filters.addView(chip("Modrinth", !sCurse, () -> {
            sCurse = false;
            show(2);
        }));
        filters.addView(chip("CurseForge", sCurse, () -> {
            sCurse = true;
            show(2);
        }));
        mContent.addView(filters);
        EditText search = new EditText(getContext());
        search.setHint(sKind == 3 ? "Search modpacks" : "Search " + BcContent.KIND_NAMES[sKind].toLowerCase(Locale.ROOT));
        search.setSingleLine();
        search.setTextColor(WHITE);
        search.setHintTextColor(GREY);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        mContent.addView(search, new LinearLayout.LayoutParams(-1, -2));
        search.setBackground(BcStyle.panel(requireContext(), false));
        search.setPadding(dp(14), dp(8), dp(14), dp(8));
        if (!sCurse) {
            LinearLayout cats = row();
            String[] sorts = {"relevance", "downloads", "newest", "updated"};
            String[] sortNames = {"Best match", "Most downloads", "Newest", "Updated"};
            int at = java.util.Arrays.asList(sorts).indexOf(BcContent.sort);
            cats.addView(chip("⇅ " + sortNames[at], false, () -> {
                BcContent.sort = sorts[(at + 1) % 4];
                show(2);
            }));
            String[] sides = {"", "client_side", "server_side"};
            String[] sideNames = {"Client or server", "Client", "Server"};
            int s = java.util.Arrays.asList(sides).indexOf(BcContent.side);
            cats.addView(chip(sideNames[s], s > 0, () -> {
                BcContent.side = sides[(s + 1) % 3];
                show(2);
            }));
            boolean grid = BcStyle.prefs().getBoolean("bc_grid", false);
            cats.addView(chip(grid ? "▦ Grid" : "☰ List", false, () -> {
                BcStyle.prefs().edit().putBoolean("bc_grid", !grid).apply();
                show(2);
            }));
            if (sKind != 3) cats.addView(chip("Install selected", true, () -> {
                if (mTicked.isEmpty()) toast("Tick the boxes first");
                else {
                    mBatch = true;
                    pickInstance(mTicked.values().iterator().next(), false, getString(R.string.curseforge_api_key).trim(), sKind);
                }
            }));
            String[] all = sKind == 0 ? new String[]{"", "optimization", "utility", "adventure", "decoration", "library", "worldgen", "technology", "magic", "mobs"}
                    : new String[]{""};
            for (String c : all) {
                boolean on = c.equals(BcContent.category);
                TextView chip = chip(c.isEmpty() ? "All" : Character.toUpperCase(c.charAt(0)) + c.substring(1), on, () -> {
                    BcContent.category = c;
                    show(2);
                });
                if (on) {
                    chip.setBackground(shape(BcStyle.accent(), 0));
                    chip.setTextColor(0xFF06210F);
                }
                cats.addView(chip);
            }
            HorizontalScrollView bar = new HorizontalScrollView(getContext());
            bar.setHorizontalScrollBarEnabled(false);
            bar.addView(cats);
            mContent.addView(bar);
        }
        LinearLayout list = list();
        search.setOnEditorActionListener((v, action, event) -> {
            results(list, search.getText().toString());
            return true;
        });
        results(list, "");
    }

    private void results(LinearLayout list, String query) {
        int serial = ++mSearchSerial;
        boolean curse = sCurse;
        int kind = sKind;
        String key = getString(R.string.curseforge_api_key).trim();
        list.removeAllViews();
        if (curse && (key.isEmpty() || key.equals("DUMMY"))) {
            list.addView(text("CurseForge needs an API key in this build. Modrinth works without one.", 13, GREY));
            return;
        }
        list.addView(text("Loading…", 13, GREY));
        IO.execute(() -> {
            try {
                List<BcContent.Project> found = BcContent.search(curse, key, kind, query);
                Tools.runOnUiThread(() -> {
                    if (serial != mSearchSerial || !isAdded()) return;
                    list.removeAllViews();
                    if (found.isEmpty()) list.addView(text("No results", 13, GREY));
                    LinearLayout line = null;
                    int n = 0;
                    boolean grid = BcStyle.prefs().getBoolean("bc_grid", false);
                    for (BcContent.Project p : found) {
                        View item = projectRow(p, curse, key, kind);
                        if (grid) {
                            if (n % 2 == 0) list.addView(line = row());
                            LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
                            half.setMargins(dp(3), dp(3), dp(3), dp(3));
                            line.addView(item, half);
                        } else list.addView(item);
                        if (n < 8) BcAnim.enter(item, BcAnim.FROM_RIGHT, 40L * n);
                        n++;
                    }
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (serial != mSearchSerial || !isAdded()) return;
                    list.removeAllViews();
                    list.addView(text("Search failed: " + e.getMessage(), 13, GREY));
                });
            }
        });
    }

    private View projectRow(BcContent.Project p, boolean curse, String key, int kind) {
        LinearLayout card = card(false);
        ImageView icon = icon(p.icon, () -> {
            try (java.io.InputStream in = BcContent.open(p.icon, null)) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 2;
                return BitmapFactory.decodeStream(in, null, options);
            } catch (Exception e) {
                return null;
            }
        });
        if (!curse && kind != 3) {
            android.widget.CheckBox tick = new android.widget.CheckBox(getContext());
            tick.setChecked(mTicked.containsKey(p.id));
            tick.setOnCheckedChangeListener((b, on) -> {
                if (on) mTicked.put(p.id, p);
                else mTicked.remove(p.id);
            });
            card.addView(tick);
        }
        card.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout labels = column();
        labels.setPadding(dp(10), 0, dp(8), 0);
        labels.addView(text(p.title, 14, WHITE));
        TextView description = text(p.description, 11, GREY);
        description.setMaxLines(2);
        labels.addView(description);
        card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(text(p.downloads >= 1000000 ? String.format(java.util.Locale.US, "%.1fM  ", p.downloads / 1e6) : p.downloads / 1000 + "K  ", 11, GREY));
        card.addView(button("⤓  Install", CARD, WHITE, () -> {
            if (kind == 3) modpack(p, curse, key);
            else {
                mBatch = false;
                pickInstance(p, curse, key, kind);
            }
        }));
        return card;
    }

    private final java.util.LinkedHashMap<String, BcContent.Project> mTicked = new java.util.LinkedHashMap<>();
    private boolean mBatch;

    private void pickInstance(BcContent.Project p, boolean curse, String key, int kind) {
        try {
            List<Instance> all = Instances.loadAllInstances();
            // The auto-made shared instance does not count as one the player created
            all.removeIf(i -> i.sharedData && i.name == null);
            if (all.isEmpty()) {
                confirm("You have no instance yet. Create one first?", () -> createDialog(() -> pickInstance(p, curse, key, kind)));
                return;
            }
            String[] names = new String[all.size()];
            for (int i = 0; i < names.length; i++)
                names[i] = name(all.get(i)) + "  (" + BcContent.loader(all.get(i)) + " " + all.get(i).versionId + ")";
            dialog("Select instance").setItems(names, (d, which) -> {
                Instance target = all.get(which);
                List<String> versions = releases();
                String mc = BcContent.gameVersion(target, versions.isEmpty() ? "" : versions.get(0));
                download(p, curse, key, kind, target, mc);
            }).show();
        } catch (Exception e) {
            Tools.showError(requireContext(), e);
        }
    }

    // Accounts

    private void accounts() throws Exception {
        LinearLayout head = row();
        LinearLayout titles = column();
        titles.addView(text("Player Accounts", 26, WHITE));
        titles.addView(text("Microsoft accounts and offline profiles in one place.", 12, GREY));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(button("+ Add Account", BcStyle.accent(), 0xFF06210F, this::addAccount));
        mContent.addView(head);
        LinearLayout list = list();
        Account current = Accounts.getCurrent();
        LinearLayout line = null;
        int n = 0;
        for (Account a : Accounts.load().accounts) {
            boolean active = current != null && current.username.equals(a.username) && current.authType == a.authType;
            LinearLayout card = card(active);
            card.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = row();
            LinearLayout buttons = row();
            ImageView face = new ImageView(getContext());
            Bitmap skin = a.getSkinFace();
            if (a.isLocal() && BcSkins.skin(a.username).isFile()) {
                Bitmap own = BitmapFactory.decodeFile(BcSkins.skin(a.username).getPath());
                if (own != null) skin = new SkinHeadRenderer().render(100, own);
            }
            if (skin != null) face.setImageBitmap(skin);
            else face.setImageResource(R.drawable.bc_logo);
            top.addView(face, new LinearLayout.LayoutParams(dp(42), dp(42)));
            LinearLayout labels = column();
            labels.setPadding(dp(10), 0, 0, 0);
            labels.addView(text(a.username, 15, WHITE));
            labels.addView(text(a.isLocal() ? "Cracked / Offline" : "Premium", 11, a.isLocal() ? GREY : 0xFF32C864));
            top.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            if (active) top.addView(text("✓  ", 18, BcStyle.accent()));
            card.addView(top);
            card.addView(buttons);
            buttons.addView(chip("Skin & Cape", false, () -> wardrobe(a)));
            buttons.addView(chip("Delete", false, () -> confirm("Remove " + a.username + "?", () -> {
                Accounts.delete(a);
                show(3);
            })));
            card.setOnClickListener(v -> {
                Accounts.setCurrent(a);
                show(3);
            });
            if (n % 2 == 0) list.addView(line = row());
            LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
            half.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(card, half);
            BcAnim.enter(card, BcAnim.FROM_LEFT, 60L * n++);
            BcAnim.enter(card, BcAnim.RISE, 70L * list.getChildCount());
        }
        TextView add = text("+\nADD ACCOUNT", 15, GREY);
        add.setGravity(Gravity.CENTER);
        GradientDrawable dash = shape(CARD, 0);
        dash.setStroke(dp(1), GREY, dp(6), dp(4));
        add.setBackground(dash);
        add.setOnClickListener(v -> addAccount());
        BcAnim.press(add);
        if (n % 2 == 0) list.addView(line = row());
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, dp(100), 1);
        cell.setMargins(dp(4), dp(4), dp(4), dp(4));
        line.addView(add, cell);
        if (n % 2 == 0) line.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));
        list.addView(chip("+  ADD ACCOUNT", false, this::addAccount));
    }

    private void addAccount() {
        Tools.swapFragment(requireActivity(), SelectAuthFragment.class, SelectAuthFragment.TAG, null);
    }

    // Skins, style and downloads

    private void wardrobe(Account a) {
        if (!a.isLocal()) {
            confirm("A Microsoft skin and cape are stored by Minecraft. Open the official skin page?",
                    () -> Tools.openURL(requireActivity(), "https://www.minecraft.net/msaprofile/mygames/editskin"));
            return;
        }
        String user = a.username;
        boolean slim = BcSkins.slimMarker(user).isFile();
        String[] items = {"Upload skin (64×64 PNG)", "Upload cape (64×32 PNG)",
                slim ? "Arms: slim (tap for classic)" : "Arms: classic (tap for slim)", "Remove skin", "Remove cape"};
        ImageView preview = new ImageView(getContext());
        preview.setImageBitmap(preview(user, slim));
        preview.setPadding(0, dp(8), 0, dp(8));
        preview.setAdjustViewBounds(true);
        preview.setMaxHeight(dp(130));
        dialog(user).setCustomTitle(preview).setItems(items, (d, w) -> {
            if (w == 0) pick("image/png", uri -> savePng(uri, BcSkins.skin(user), true));
            else if (w == 1) pick("image/png", uri -> savePng(uri, BcSkins.cape(user), false));
            else if (w == 2) {
                try {
                    if (slim) BcSkins.slimMarker(user).delete();
                    else BcSkins.slimMarker(user).createNewFile();
                } catch (Exception e) {
                    toast(e.getMessage());
                }
            } else {
                (w == 3 ? BcSkins.skin(user) : BcSkins.cape(user)).delete();
                show(3);
            }
        }).show();
    }

    /** Front view of the skin, with the cape shown beside it. */
    private Bitmap preview(String user, boolean slim) {
        Bitmap out = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        Bitmap s = BitmapFactory.decodeFile(BcSkins.skin(user).getPath());
        if (s != null) {
            int u = s.getWidth() / 64, arm = slim ? 3 : 4;
            boolean modern = s.getHeight() == s.getWidth();
            part(c, s, u, 8, 8, 8, 8, 4, 0);
            part(c, s, u, 40, 8, 8, 8, 4, 0);
            part(c, s, u, 20, 20, 8, 12, 4, 8);
            part(c, s, u, 44, 20, arm, 12, 4 - arm, 8);
            part(c, s, u, modern ? 36 : 44, modern ? 52 : 20, arm, 12, 12, 8);
            part(c, s, u, 4, 20, 4, 12, 4, 20);
            part(c, s, u, modern ? 20 : 4, modern ? 52 : 20, 4, 12, 8, 20);
        }
        Bitmap cape = BitmapFactory.decodeFile(BcSkins.cape(user).getPath());
        if (cape != null) part(c, cape, cape.getWidth() / 64, 1, 1, 10, 16, 20, 8);
        return out;
    }

    private void part(android.graphics.Canvas c, Bitmap b, int u, int x, int y, int w, int h, int dx, int dy) {
        android.graphics.Paint sharp = new android.graphics.Paint();
        sharp.setFilterBitmap(false);
        c.drawBitmap(b, new android.graphics.Rect(x * u, y * u, (x + w) * u, (y + h) * u),
                new android.graphics.Rect(dx * 10, dy * 10, (dx + w) * 10, (dy + h) * 10), sharp);
    }

    private void savePng(Uri uri, File target, boolean skin) {
        try (InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
            Bitmap b = BitmapFactory.decodeStream(in);
            if (b == null || b.getWidth() % 64 != 0 || (b.getHeight() * 2 != b.getWidth() && !(skin && b.getHeight() == b.getWidth()))) {
                toast(skin ? "A skin must be 64×64 or 64×32" : "A cape must be 64×32");
                return;
            }
            try (FileOutputStream out = new FileOutputStream(target)) {
                b.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            toast("Saved. It will show the next time you launch.");
            show(3);
        } catch (Exception e) {
            toast(e.getMessage());
        }
    }

    private interface Picked {
        void use(Uri uri);
    }

    private void pick(String type, Picked then) {
        mPicked = then;
        filePicker.launch(type);
    }

    private File copyIn(Uri uri, String base) throws Exception {
        String original = Tools.getFileName(requireContext(), uri);
        String ending = original != null && original.contains(".") ? original.substring(original.lastIndexOf('.')) : ".png";
        File dir = new File(Tools.DIR_DATA, "bc_media");
        dir.mkdirs();
        File out = new File(dir, base + System.currentTimeMillis() + ending.toLowerCase(Locale.ROOT));
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) if (f.getName().startsWith(base)) f.delete();
        try (InputStream in = requireContext().getContentResolver().openInputStream(uri);
             FileOutputStream os = new FileOutputStream(out)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) != -1; ) os.write(b, 0, n);
        }
        return out;
    }

    private void setBackground(String source) {
        BcStyle.prefs().edit().putString("bc_background", source).apply();
        ((LauncherActivity) requireActivity()).refreshBackground();
    }

    private static int sSection;

    private void settings() {
        android.content.Context c = requireContext();
        com.banglaclient.app.prefs.LauncherPreferences.loadPreferences(c);
        int ram = com.banglaclient.app.prefs.LauncherPreferences.PREF_RAM_ALLOCATION;
        int scale = Math.round(com.banglaclient.app.prefs.LauncherPreferences.PREF_SCALE_FACTOR * 100);
        android.app.ActivityManager.MemoryInfo info = new android.app.ActivityManager.MemoryInfo();
        ((android.app.ActivityManager) c.getSystemService(android.content.Context.ACTIVITY_SERVICE)).getMemoryInfo(info);
        int total = (int) (info.totalMem / 1048576);

        mContent.setGravity(Gravity.TOP);
        LinearLayout split = row();
        split.setGravity(Gravity.TOP);
        LinearLayout side = column();
        side.setBackground(BcStyle.panel(c, false));
        side.setPadding(dp(6), dp(6), dp(6), dp(6));
        String[] names = {"Appearance", "Launch", "Performance", "Display", "Storage"};
        for (int n = 0; n < names.length; n++) {
            final int at = n;
            TextView item = chip(names[n], n == sSection, () -> {
                sSection = at;
                show(5);
            });
            item.setGravity(Gravity.START);
            int[] icons = {R.drawable.bc_set_look, R.drawable.bc_set_launch, R.drawable.bc_set_speed, R.drawable.bc_set_display, R.drawable.bc_set_storage};
            item.setCompoundDrawablesWithIntrinsicBounds(icons[n], 0, 0, 0);
            item.setCompoundDrawablePadding(dp(8));
            item.getCompoundDrawables()[0].mutate().setTint(n == sSection ? BcStyle.accent() : GREY);
            if (n == sSection) item.setTextColor(BcStyle.accent());
            side.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
        split.addView(side, new LinearLayout.LayoutParams(dp(140), -1));
        LinearLayout body = column();
        body.setPadding(dp(8), 0, 0, 0);
        LinearLayout stats = row();
        String[] values = {"Memory\n" + ram + " MB", "Resolution\n" + scale + "%", "Device RAM\n" + total + " MB"};
        for (String value : values) {
            TextView t = text(value, 12, WHITE);
            t.setBackground(BcStyle.panel(c, false));
            t.setPadding(dp(10), dp(6), dp(10), dp(6));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(3), 0, dp(3), 0);
            stats.addView(t, p);
        }
        body.addView(stats);
        ScrollView scroll = new ScrollView(c);
        LinearLayout page = column();
        scroll.addView(page);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (sSection == 0) {
            page.addView(option("Background, cursor and colors", "Wallpaper, pointer, glass and accent", "Open", () -> show(4)));
            boolean light = BcStyle.light();
            page.addView(option("Color theme", "Dark or light glass", light ? "Light" : "Dark", () -> {
                BcStyle.prefs().edit().putBoolean("bc_light", !light).apply();
                restyle();
            }));
            boolean bangla = BcStyle.prefs().getBoolean("bc_bangla", false);
            page.addView(option("Language", "Main menus and buttons", bangla ? "বাংলা" : "English", () -> {
                BcStyle.prefs().edit().putBoolean("bc_bangla", !bangla).apply();
                restyle();
            }));
            boolean square = BcStyle.radius() == 0;
            page.addView(option("Interface shape", "BanglaGlass corners or square Minecraft corners", square ? "Minecraft" : "BanglaGlass", () -> {
                BcStyle.prefs().edit().putInt("bc_radius", square ? 22 : 0).apply();
                show(5);
            }));
            boolean motion = BcStyle.prefs().getBoolean("bc_motion", true);
            page.addView(option("Interface motion", "Animate pages and cards", motion ? "On" : "Off", () -> {
                BcStyle.prefs().edit().putBoolean("bc_motion", !motion).apply();
                show(5);
            }));
        } else if (sSection == 1) {
            page.addView(option("Launch and Java options", "Runtime, JVM arguments and more", "Open", this::advanced));
            page.addView(option("Game log", "Share the latest log", "Share", () -> Tools.shareLog(c)));
        } else if (sSection == 2) {
            slider(page, "Memory for Minecraft (MB)", "allocation", ram, 512, Math.max(1024, total * 3 / 4));
        } else if (sSection == 3) {
            slider(page, "Game resolution (%)", "resolutionRatio", scale, 25, 100);
            page.addView(option("Renderer and video", "All video options", "Open", this::advanced));
        } else {
            java.io.File dir = new java.io.File(Tools.DIR_GAME_HOME);
            page.addView(option("Free space", dir.getUsableSpace() / 1048576 + " MB available", "Open folder",
                    () -> Tools.openPath(c, dir, false)));
        }
        split.addView(body, new LinearLayout.LayoutParams(0, -1, 1));
        mContent.addView(split, new LinearLayout.LayoutParams(-1, -1));
    }

    private void restyle() {
        ((LauncherActivity) requireActivity()).refreshBackground();
        onViewCreated(requireView(), null);
        show(5);
    }

    private void advanced() {
        Tools.swapFragment(requireActivity(), LauncherPreferenceFragment.class, LauncherActivity.SETTING_FRAGMENT_TAG, null);
    }

    private View option(String title, String detail, String action, Runnable run) {
        LinearLayout card = card(false);
        LinearLayout labels = column();
        labels.addView(text(title, 13, WHITE));
        labels.addView(text(detail, 10, GREY));
        card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(chip(action, true, run));
        return card;
    }

    private void slider(LinearLayout page, String title, String key, int value, int min, int max) {
        TextView label = text(title + ": " + value, 13, WHITE);
        android.widget.SeekBar bar = new android.widget.SeekBar(requireContext());
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar b, int p, boolean user) {
                label.setText(title + ": " + (p + min));
            }
            public void onStartTrackingTouch(android.widget.SeekBar b) {}
            public void onStopTrackingTouch(android.widget.SeekBar b) {
                BcStyle.prefs().edit().putInt(key, b.getProgress() + min).apply();
                show(5);
            }
        });
        page.addView(label);
        page.addView(bar, new LinearLayout.LayoutParams(-1, dp(40)));
    }

    private void style() {
        LinearLayout list = list();
        list.addView(text("Background", 18, WHITE));
        list.addView(chip("Original Minecraft (matches your version)", "mc:auto".equals(BcStyle.background()), () -> setBackground("mc:auto")));
        HorizontalScrollView scroll = new HorizontalScrollView(getContext());
        LinearLayout tiles = row();
        for (String art : new String[]{"overworld", "sunset", "cherry", "snow", "nether", "end"}) {
            tiles.addView(tile("asset:" + art, art, () -> {
                try (InputStream in = requireContext().getAssets().open("backgrounds/" + art + ".webp")) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = 8;
                    return BitmapFactory.decodeStream(in, null, o);
                } catch (Exception e) {
                    return null;
                }
            }));
        }
        File[] versions = new File(Tools.DIR_HOME_VERSION).listFiles();
        if (versions != null) for (File v : versions) {
            File jar = new File(v, v.getName() + ".jar");
            if (!jar.isFile() || jar.length() < 1000000) continue;
            tiles.addView(tile("jar:" + jar.getPath(), "Minecraft " + v.getName(), () -> {
                try {
                    return BcBackgroundView.panorama(jar);
                } catch (Exception e) {
                    return null;
                }
            }));
        }
        scroll.addView(tiles);
        list.addView(scroll);
        list.addView(text("Official Minecraft panoramas appear here after you play a version.", 11, GREY));
        LinearLayout own = row();
        own.addView(chip("Upload photo or GIF", false, () -> pick("image/*", uri -> {
            try {
                setBackground(copyIn(uri, "background").getPath());
            } catch (Exception e) {
                toast(e.getMessage());
            }
        })));
        own.addView(chip("Upload video", false, () -> pick("video/*", uri -> {
            try {
                File video = copyIn(uri, "background");
                dialog("Video background").setMessage(BcBackgroundView.videoReport(requireContext(), video))
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Use it", (d, w) -> setBackground(video.getPath())).show();
            } catch (Exception e) {
                toast(e.getMessage());
            }
        })));
        list.addView(own);
        slider(list, "Glass strength", "bc_glass", 100, BcStyle.glass());
        slider(list, "Corner roundness", "bc_radius", 28, BcStyle.radius());
        slider(list, "Background darkness", "bc_dim", 80, BcStyle.dim());
        if (Build.VERSION.SDK_INT >= 31) slider(list, "Background blur", "bc_blur", 40, BcStyle.blur());
        list.addView(text("Accent colour", 13, WHITE));
        LinearLayout colors = row();
        for (int color : BcStyle.ACCENTS) {
            colors.addView(button(color == BcStyle.accent() ? "✓" : "   ", color, WHITE, () -> {
                BcStyle.prefs().edit().putInt("bc_accent", color).apply();
                show(4);
            }));
        }
        list.addView(colors);
        list.addView(text("Mouse cursor", 13, WHITE));
        LinearLayout cursor = row();
        cursor.addView(chip("Upload cursor image", false, () -> pick("image/*", uri -> {
            try (InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b == null) throw new Exception("Not an image");
                if (b.getWidth() > 128) b = Bitmap.createScaledBitmap(b, 128, Math.max(1, 128 * b.getHeight() / b.getWidth()), true);
                try (FileOutputStream out = new FileOutputStream(BcStyle.cursorFile())) {
                    b.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                toast("Cursor saved");
            } catch (Exception e) {
                toast(e.getMessage());
            }
        })));
        cursor.addView(chip("Use default cursor", false, () -> {
            BcStyle.cursorFile().delete();
            toast("Default cursor restored");
        }));
        list.addView(cursor);
    }

    private View tile(String source, String label, Loader loader) {
        LinearLayout box = column();
        box.setPadding(dp(4), dp(4), dp(4), dp(4));
        boolean active = source.equals(BcStyle.background());
        if (active) box.setBackground(BcStyle.panel(requireContext(), true));
        ImageView image = icon(source, loader);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        box.addView(image, new LinearLayout.LayoutParams(dp(120), dp(68)));
        box.addView(text(label, 11, active ? WHITE : GREY));
        BcAnim.press(box);
        box.setOnClickListener(v -> {
            setBackground(source);
            show(4);
        });
        return box;
    }

    private void slider(LinearLayout list, String label, String key, int max, int value) {
        list.addView(text(label, 13, WHITE));
        SeekBar bar = new SeekBar(getContext());
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean user) {}

            @Override
            public void onStartTrackingTouch(SeekBar s) {}

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                BcStyle.prefs().edit().putInt(key, s.getProgress()).apply();
                ((LauncherActivity) requireActivity()).refreshBackground();
            }
        });
        list.addView(bar, new LinearLayout.LayoutParams(-1, dp(32)));
    }

    private void modpack(BcContent.Project p, boolean curse, String key) {
        ModpackApi api = new CommonApi(key);
        ModItem item = new ModItem(curse ? Constants.SOURCE_CURSEFORGE : Constants.SOURCE_MODRINTH, true,
                p.id, p.title, p.description, p.icon);
        toast("Loading versions…");
        IO.execute(() -> {
            ModDetail detail = api.getModDetails(item);
            Tools.runOnUiThread(() -> {
                if (!isAdded() || isStateSaved()) return;
                if (detail == null) toast("Could not load this modpack");
                else dialog(p.title).setItems(detail.versionNames, (d, which) -> {
                    api.handleModpackInstallation(requireContext().getApplicationContext(), detail, which);
                    toast("Installing. A new instance will be created.");
                }).show();
            });
        });
    }

    private void download(BcContent.Project p, boolean curse, String key, int kind, Instance target, String mc) {
        LinearLayout body = column();
        body.setPadding(dp(20), dp(12), dp(20), dp(12));
        TextView file = text("Preparing…", 13, WHITE);
        TextView size = text("", 11, GREY);
        ProgressBar bar = new ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        body.addView(file);
        body.addView(bar, new LinearLayout.LayoutParams(-1, dp(18)));
        body.addView(size);
        AlertDialog window = dialog("Downloading " + p.title).setView(body).setCancelable(false).create();
        window.show();
        List<BcContent.Project> queue = mBatch ? new ArrayList<>(mTicked.values()) : java.util.Collections.singletonList(p);
        BcContent.progress = (name, done, total) -> Tools.runOnUiThread(() -> {
            file.setText(name);
            size.setText(total > 0 ? String.format(Locale.US, "%.2f / %.2f MB", done / 1048576f, total / 1048576f)
                    : String.format(Locale.US, "%.2f MB", done / 1048576f));
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(BcStyle.accent()));
            if (total > 0) {
                android.animation.ObjectAnimator.ofInt(bar, "progress", (int) (done * 1000 / total)).setDuration(250).start();
                size.append("  ·  " + done * 100 / total + "%");
            }
        });
        IO.execute(() -> {
            String message = p.title + " installed";
            try {
                for (BcContent.Project q : queue) BcContent.install(curse, key, kind, q, target, mc);
                if (queue.size() > 1) message = queue.size() + " items installed";
            } catch (Exception e) {
                message = e.getMessage();
            }
            String result = message;
            Tools.runOnUiThread(() -> {
                BcContent.progress = null;
                if (!isAdded()) return;
                window.dismiss();
                toast(result);
            });
        });
    }

    // Helpers

    private interface Task {
        void run() throws Exception;
    }

    private interface Loader {
        Bitmap load();
    }

    private void background(Task task, Runnable done) {
        IO.execute(() -> {
            try {
                task.run();
                Tools.runOnUiThread(() -> {
                    if (isAdded() && !isStateSaved()) done.run();
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (isAdded()) toast(e.getMessage());
                });
            }
        });
    }

    private ImageView icon(String key, Loader loader) {
        ImageView view = new ImageView(getContext());
        view.setBackground(shape(LINE, 0));
        if (key == null || key.isEmpty()) return view;
        Bitmap cached = ICONS.get(key);
        if (cached != null) view.setImageBitmap(cached);
        else IO.execute(() -> {
            Bitmap b = loader.load();
            if (b == null) return;
            ICONS.put(key, b);
            view.post(() -> view.setImageBitmap(b));
        });
        return view;
    }

    private static String name(Instance i) {
        return i.name == null || i.name.isEmpty() ? "Default" : i.name;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable shape(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(BcStyle.radius()));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(getContext());
        if (BcStyle.prefs().getBoolean("bc_bangla", false)) {
            String[][] bn = {{"Home","হোম"},{"Profiles","প্রোফাইল"},{"Browse","ব্রাউজ"},{"Accounts","অ্যাকাউন্ট"},{"Style","স্টাইল"},{"Settings","সেটিংস"},{"More","আরও"},{"Mods","মড"},{"Tools","টুলস"},{"Share log","লগ শেয়ার"},{"▶   Launch Game","▶   গেম চালু করুন"},{"Player Accounts","প্লেয়ার অ্যাকাউন্ট"},{"+ New instance","+ নতুন প্রোফাইল"},{"+ Add Account","+ অ্যাকাউন্ট যোগ"},{"⤓  Install","⤓  ইনস্টল"},{"Open","খুলুন"},{"On","চালু"},{"Off","বন্ধ"},{"Interface motion","অ্যানিমেশন"},{"Color theme","থিম"},{"Language","ভাষা"}};
            for (String[] pair : bn) if (pair[0].equals(s)) s = pair[1];
        }
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private TextView button(String s, int fill, int color, Runnable action) {
        TextView t = text(s, 13, color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setBackground(shape(fill, 0));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(3), dp(4), dp(3), dp(4));
        t.setLayoutParams(p);
        t.setOnClickListener(v -> action.run());
        BcAnim.press(t);
        return t;
    }

    private TextView chip(String s, boolean active, Runnable action) {
        return button(s, active ? LINE : CARD, active ? WHITE : GREY, action);
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(getContext());
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout card(boolean active) {
        LinearLayout l = row();
        l.setPadding(dp(10), dp(8), dp(10), dp(8));
        l.setBackground(BcStyle.panel(requireContext(), active));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(4), 0, dp(4));
        l.setLayoutParams(p);
        return l;
    }

    private LinearLayout list() {
        mContent.setGravity(Gravity.TOP);
        ScrollView scroll = new ScrollView(getContext());
        LinearLayout list = column();
        scroll.addView(list);
        mContent.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return list;
    }

    private Spinner spinner(List<String> items) {
        Spinner s = new Spinner(getContext());
        s.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, items));
        return s;
    }

    private AlertDialog.Builder dialog(String title) {
        Context c = requireContext();
        return new AlertDialog.Builder(c, R.style.BanglaClient_Dialog).setTitle(title);
    }

    private void confirm(String message, Runnable yes) {
        dialog("Bangla Client").setMessage(message).setNegativeButton("Cancel", null)
                .setPositiveButton("OK", (d, w) -> yes.run()).show();
    }

    private void toast(String s) {
        if (getContext() != null) Toast.makeText(getContext(), s, Toast.LENGTH_LONG).show();
    }
}
