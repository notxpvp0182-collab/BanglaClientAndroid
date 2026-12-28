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

import java.io.File;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The launcher shell: top tabs for Home, Instances, Browse, Accounts and Settings. */
public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";
    private static final String[] TABS = {"Home", "Instances", "Browse", "Accounts", "Settings"};
    private static final int BG = 0xFF090A0E, CARD = 0xFF13141A, LINE = 0xFF262833,
            RED = 0xFFD92328, WHITE = 0xFFF4F4F6, GREY = 0xFF9A9CA8;
    private static final ExecutorService IO = Executors.newFixedThreadPool(4);
    private static final LruCache<String, Bitmap> ICONS = new LruCache<>(60);
    private static int sTab, sKind;
    private static boolean sCurse;

    private final ActivityResultLauncher<Object> jarPicker =
            registerForActivityResult(new OpenDocumentWithExtension("jar"), data -> {
                if (data != null) Tools.launchModInstaller(requireContext(), data);
            });
    private LinearLayout mContent, mTabs;
    private int mSearchSerial;

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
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
        bar.addView(mTabs);
        bar.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));
        root.addView(bar);
        mContent = column();
        mContent.setPadding(dp(16), dp(4), dp(16), dp(8));
        root.addView(mContent, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    @Override
    public void onResume() {
        super.onResume();
        show(sTab);
    }

    private void show(int tab) {
        if (tab == 4) {
            Tools.swapFragment(requireActivity(), LauncherPreferenceFragment.class, LauncherActivity.SETTING_FRAGMENT_TAG, null);
            return;
        }
        sTab = tab;
        mTabs.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            mTabs.addView(chip(TABS[i], i == tab, () -> show(index)));
        }
        mContent.removeAllViews();
        mSearchSerial++;
        try {
            if (tab == 0) home();
            else if (tab == 1) instances();
            else if (tab == 2) browse();
            else accounts();
        } catch (Exception e) {
            Tools.showError(requireContext(), e);
        }
    }

    // Home

    private void home() throws Exception {
        Instances.loadDisplay();
        Instance i = Instances.loadSelectedInstance();
        mContent.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        TextView title = text(i == null ? "No instance" : name(i), 30, WHITE);
        title.setGravity(Gravity.CENTER);
        mContent.addView(title);
        Account account = Accounts.getCurrent();
        TextView info = text((i == null ? "" : BcContent.loader(i) + " · " + i.versionId + " · ")
                + (account == null ? "No account" : account.username), 12, GREY);
        info.setGravity(Gravity.CENTER);
        mContent.addView(info);
        LinearLayout actions = row();
        actions.setGravity(Gravity.CENTER);
        actions.addView(button("▶  Launch game", WHITE, BG, () -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true)));
        if (i != null) actions.addView(chip("Mods", false, () -> manage(i, 0)));
        actions.addView(chip("Instances", false, () -> show(1)));
        actions.addView(chip("Share log", false, () -> Tools.shareLog(requireContext())));
        actions.addView(chip("More", false, this::more));
        mContent.addView(actions, new LinearLayout.LayoutParams(-1, -2));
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
        head.addView(text("Instances", 20, WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(button("+ New instance", RED, WHITE, () -> createDialog(null)));
        mContent.addView(head);
        Instance selected = Instances.loadSelectedInstance();
        LinearLayout list = list();
        for (Instance i : Instances.loadAllInstances()) {
            boolean active = selected != null && selected.versionId != null && selected.versionId.equals(i.versionId)
                    && name(selected).equals(name(i));
            LinearLayout card = card(active);
            LinearLayout labels = column();
            labels.addView(text(name(i), 15, WHITE));
            labels.addView(text(BcContent.loader(i) + " · " + i.versionId, 11, GREY));
            card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(chip("Content", false, () -> manage(i, 0)));
            card.addView(chip("Folder", false, () -> Tools.openPath(requireContext(), i.getGameDirectory(), false)));
            card.addView(chip("Edit", false, () -> {
                Instances.setSelectedInstance(i);
                Tools.swapFragment(requireActivity(), InstanceEditorFragment.class, InstanceEditorFragment.TAG, null);
            }));
            card.addView(chip("Delete", false, () -> confirm("Delete " + name(i) + "?", () -> {
                try {
                    Instances.removeInstance(i);
                } catch (Exception e) {
                    toast(e.getMessage());
                }
                show(1);
            })));
            card.addView(button("▶", RED, WHITE, () -> {
                Instances.setSelectedInstance(i);
                ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
            }));
            card.setOnClickListener(v -> {
                Instances.setSelectedInstance(i);
                show(1);
            });
            list.addView(card);
        }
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
        LinearLayout filters = row();
        for (int k = 0; k < 3; k++) {
            final int kind = k;
            filters.addView(chip(BcContent.KIND_NAMES[k], k == sKind, () -> {
                sKind = kind;
                show(2);
            }));
        }
        filters.addView(chip("Modpacks", false, () ->
                Tools.swapFragment(requireActivity(), SearchModFragment.class, SearchModFragment.TAG, null)));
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
        search.setHint("Search " + BcContent.KIND_NAMES[sKind].toLowerCase(Locale.ROOT));
        search.setSingleLine();
        search.setTextColor(WHITE);
        search.setHintTextColor(GREY);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        mContent.addView(search, new LinearLayout.LayoutParams(-1, -2));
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
                    for (BcContent.Project p : found) list.addView(projectRow(p, curse, key, kind));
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
        card.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout labels = column();
        labels.setPadding(dp(10), 0, dp(8), 0);
        labels.addView(text(p.title, 14, WHITE));
        TextView description = text(p.description, 11, GREY);
        description.setMaxLines(2);
        labels.addView(description);
        card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(text(p.downloads >= 1000000 ? p.downloads / 1000000 + "M  " : p.downloads / 1000 + "K  ", 11, GREY));
        card.addView(chip("Install", false, () -> pickInstance(p, curse, key, kind)));
        return card;
    }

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
                toast("Installing " + p.title + "…");
                background(() -> BcContent.install(curse, key, kind, p, target, mc),
                        () -> toast(p.title + " installed"));
            }).show();
        } catch (Exception e) {
            Tools.showError(requireContext(), e);
        }
    }

    // Accounts

    private void accounts() throws Exception {
        LinearLayout head = row();
        LinearLayout titles = column();
        titles.addView(text("Player Accounts", 20, WHITE));
        titles.addView(text("Microsoft accounts and offline profiles in one place.", 12, GREY));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(button("+ Add Account", RED, WHITE, this::addAccount));
        mContent.addView(head);
        LinearLayout list = list();
        Account current = Accounts.getCurrent();
        for (Account a : Accounts.load().accounts) {
            boolean active = current != null && current.username.equals(a.username) && current.authType == a.authType;
            LinearLayout card = card(active);
            ImageView face = new ImageView(getContext());
            Bitmap skin = a.getSkinFace();
            if (skin != null) face.setImageBitmap(skin);
            else face.setImageResource(R.drawable.bc_logo);
            card.addView(face, new LinearLayout.LayoutParams(dp(42), dp(42)));
            LinearLayout labels = column();
            labels.setPadding(dp(10), 0, 0, 0);
            labels.addView(text(a.username, 15, WHITE));
            labels.addView(text(a.isLocal() ? "Cracked / Offline" : "Premium", 11, a.isLocal() ? GREY : 0xFF32C864));
            card.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            if (active) card.addView(text("✓  ", 18, RED));
            card.addView(chip("Delete", false, () -> confirm("Remove " + a.username + "?", () -> {
                Accounts.delete(a);
                show(3);
            })));
            card.setOnClickListener(v -> {
                Accounts.setCurrent(a);
                show(3);
            });
            list.addView(card);
        }
        list.addView(chip("+  ADD ACCOUNT", false, this::addAccount));
    }

    private void addAccount() {
        Tools.swapFragment(requireActivity(), SelectAuthFragment.class, SelectAuthFragment.TAG, null);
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
        d.setCornerRadius(dp(8));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(getContext());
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
        l.setBackground(shape(CARD, active ? RED : LINE));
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
        return new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title);
    }

    private void confirm(String message, Runnable yes) {
        dialog("Bangla Client").setMessage(message).setNegativeButton("Cancel", null)
                .setPositiveButton("OK", (d, w) -> yes.run()).show();
    }

    private void toast(String s) {
        if (getContext() != null) Toast.makeText(getContext(), s, Toast.LENGTH_LONG).show();
    }
}
