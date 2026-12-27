package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.GeckoRuntime;

import java.util.List;
import java.util.Locale;

/**
 * Dedicated Workshop Store UI for System, Shield, OSINT, and Browser plugins,
 * with full per-source control, JSON import, and live installation.
 */
public final class WorkshopDialog {

    private WorkshopDialog() {}

    public static void show(
            Activity activity,
            ShizukuHelper shizuku,
            GeckoRuntime runtime,
            boolean ar,
            String initialSection,
            Runnable onChanged
    ) {
        show(activity, shizuku, runtime, ar, initialSection, true, onChanged);
    }

    public static void show(
            Activity activity,
            ShizukuHelper shizuku,
            GeckoRuntime runtime,
            boolean ar,
            String initialSection,
            boolean lockToSection,
            Runnable onChanged
    ) {
        final String[] curSection = {
                initialSection != null ? initialSection : WorkshopManager.SECTION_SYSTEM
        };
        final int[] curTab = {0}; // 0=Catalog, 1=Installed, 2=Sources
        final String[] query = {""};

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        // Section Switcher (shown only when unlocked, e.g. from Settings)
        LinearLayout secRow = new LinearLayout(activity);
        secRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.bottomMargin = UiKit.dp(activity, 8);
        secRow.setLayoutParams(srLp);

        String[][] sections = {
                {WorkshopManager.SECTION_SYSTEM, Strings.t(ar, "النظام", "System")},
                {WorkshopManager.SECTION_SHIELD, Strings.t(ar, "الدرع", "Shield")},
                {WorkshopManager.SECTION_OSINT, Strings.t(ar, "OSINT", "OSINT")},
                {WorkshopManager.SECTION_BROWSER, Strings.t(ar, "المتصفح", "Browser")},
                {WorkshopManager.SECTION_THEMES, Strings.t(ar, "الثيمات", "Themes")}
        };
        TextView[] secPills = new TextView[sections.length];
        for (int i = 0; i < sections.length; i++) {
            secPills[i] = UiKit.makePill(activity, sections[i][1],
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 10);
            secPills[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < sections.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
            secRow.addView(secPills[i], lp);
        }
        if (!lockToSection) {
            root.addView(secRow);
        }

        // Sub-tabs (Catalog / Installed / Sources)
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView tCat = UiKit.makePill(activity, Strings.t(ar, "الكتالوج", "Catalog"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        TextView tInst = UiKit.makePill(activity, Strings.t(ar, "المثبّتة", "Installed"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 10);
        TextView tSrc = UiKit.makePill(activity, Strings.t(ar, "المصادر", "Sources"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 10);
        TextView[] tabPills = {tCat, tInst, tSrc};
        for (int i = 0; i < tabPills.length; i++) {
            tabPills[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < tabPills.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
            tabRow.addView(tabPills[i], lp);
        }
        root.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            for (int i = 0; i < sections.length; i++) {
                boolean active = sections[i][0].equals(curSection[0]);
                secPills[i].setBackground(UiKit.rippleRound(activity,
                        active ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                        active ? Color.TRANSPARENT : UiKit.BORDER, 10));
                secPills[i].setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
            }
            for (int i = 0; i < tabPills.length; i++) {
                boolean active = curTab[0] == i;
                tabPills[i].setBackground(UiKit.rippleRound(activity,
                        active ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        active ? Color.TRANSPARENT : UiKit.BORDER, 10));
                tabPills[i].setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
            }

            host.removeAllViews();
            if (curTab[0] == 0) {
                renderCatalogTab(activity, host, curSection[0], query, shizuku, runtime, ar, onChanged, render[0]);
            } else if (curTab[0] == 1) {
                renderInstalledTab(activity, host, curSection[0], shizuku, runtime, ar, onChanged, render[0]);
            } else {
                renderSourcesTab(activity, host, curSection[0], ar, render[0]);
            }
        };

        for (int i = 0; i < sections.length; i++) {
            final String sec = sections[i][0];
            secPills[i].setOnClickListener(v -> {
                curSection[0] = sec;
                render[0].run();
            });
        }
        for (int i = 0; i < tabPills.length; i++) {
            final int idx = i;
            tabPills[i].setOnClickListener(v -> {
                curTab[0] = idx;
                render[0].run();
            });
        }
        render[0].run();

        String modalTitle = Strings.t(ar, "الورشة (Workshop Store)", "Workshop Plugin Store");
        if (lockToSection) {
            if (WorkshopManager.SECTION_SYSTEM.equals(curSection[0])) modalTitle = Strings.t(ar, "إضافات النظام (System Plugins)", "System Plugins");
            else if (WorkshopManager.SECTION_SHIELD.equals(curSection[0])) modalTitle = Strings.t(ar, "إضافات الدرع (Shield Plugins)", "Shield Plugins");
            else if (WorkshopManager.SECTION_OSINT.equals(curSection[0])) modalTitle = Strings.t(ar, "إضافات الاستخبارات (OSINT Plugins)", "OSINT Plugins");
            else if (WorkshopManager.SECTION_BROWSER.equals(curSection[0])) modalTitle = Strings.t(ar, "إضافات المتصفح (Firefox Add-ons)", "Browser Plugins & Add-ons");
            else if (WorkshopManager.SECTION_THEMES.equals(curSection[0])) modalTitle = Strings.t(ar, "متجر الثيمات (Themes Store)", "Themes Workshop");
        }

        UiKit.showStyledModal(
                activity,
                modalTitle,
                Strings.t(ar, "إضافات مخصصة ومصادر قابلة للتحكم لهذا القسم", "Dedicated plugins & controllable sources for this section"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static void renderCatalogTab(
            Activity activity,
            LinearLayout host,
            String section,
            String[] query,
            ShizukuHelper shizuku,
            GeckoRuntime runtime,
            boolean ar,
            Runnable onChanged,
            Runnable refresh
    ) {
        EditText search = makeInput(activity,
                Strings.t(ar, "ابحث في إضافات هذا القسم...", "Search plugins in this store..."),
                query[0]);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        host.addView(search, sLp);

        LinearLayout liveResultsBox = new LinearLayout(activity);
        liveResultsBox.setOrientation(LinearLayout.VERTICAL);

        if (WorkshopManager.SECTION_BROWSER.equals(section)) {
            LinearLayout amoRow = new LinearLayout(activity);
            amoRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            aLp.bottomMargin = UiKit.dp(activity, 8);
            amoRow.setLayoutParams(aLp);

            TextView amoSearch = UiKit.makePill(activity,
                    Strings.t(ar, "بحث متجر موزيلا الحي (AMO)", "Search Live Mozilla Store"),
                    UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 10.5f, 10);
            amoSearch.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            b1.setMarginEnd(UiKit.dp(activity, 5));
            amoSearch.setOnClickListener(v -> {
                amoSearch.setText(Strings.t(ar, "جاري البحث في AMO...", "Searching AMO..."));
                WorkshopManager.searchMozillaAmoAsync(query[0], (ok, res, msg) -> {
                    amoSearch.setText(Strings.t(ar, "بحث متجر موزيلا الحي (AMO)", "Search Live Mozilla Store"));
                    liveResultsBox.removeAllViews();
                    if (!ok || res.isEmpty()) {
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    for (WorkshopManager.WorkshopPlugin p : res) {
                        liveResultsBox.addView(buildPluginCard(activity, p, false, false, shizuku, runtime, ar, onChanged, refresh));
                    }
                });
            });
            amoRow.addView(amoSearch, b1);

            TextView openAmo = UiKit.makePill(activity,
                    Strings.t(ar, "فتح addons.mozilla.org", "Open Firefox Store"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 10.5f, 10);
            openAmo.setGravity(Gravity.CENTER);
            openAmo.setOnClickListener(v -> {
                if (activity instanceof MainActivity) {
                    ((MainActivity) activity).openUrlFromWorkshop("https://addons.mozilla.org/android/");
                }
            });
            amoRow.addView(openAmo, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            host.addView(amoRow);
        } else if (WorkshopManager.SECTION_SHIELD.equals(section)) {
            TextView flSearch = UiKit.makePill(activity,
                    Strings.t(ar, "بحث فهرس FilterLists العالمي الحي", "Search Global FilterLists.com Directory"),
                    UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
            flSearch.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams flLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            flLp.bottomMargin = UiKit.dp(activity, 8);
            flSearch.setOnClickListener(v -> {
                flSearch.setText(Strings.t(ar, "جاري الاتصال بـ FilterLists...", "Querying FilterLists..."));
                WorkshopManager.searchFilterListsAsync(query[0], (ok, res, msg) -> {
                    flSearch.setText(Strings.t(ar, "بحث فهرس FilterLists العالمي الحي", "Search Global FilterLists.com Directory"));
                    liveResultsBox.removeAllViews();
                    if (!ok || res.isEmpty()) {
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    for (WorkshopManager.WorkshopPlugin p : res) {
                        liveResultsBox.addView(buildPluginCard(activity, p, false, false, shizuku, runtime, ar, onChanged, refresh));
                    }
                });
            });
            host.addView(flSearch, flLp);
        }

        host.addView(liveResultsBox);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        host.addView(listBox);

        Runnable populate = () -> {
            listBox.removeAllViews();
            List<WorkshopManager.WorkshopPlugin> items = WorkshopManager.getCatalogForSection(activity, section);
            String q = query[0].trim().toLowerCase(Locale.ROOT);
            int shown = 0;
            for (WorkshopManager.WorkshopPlugin p : items) {
                String title = Strings.t(ar, p.nameAr, p.nameEn);
                String desc = Strings.t(ar, p.descAr, p.descEn);
                if (!q.isEmpty() && !title.toLowerCase(Locale.ROOT).contains(q)
                        && !desc.toLowerCase(Locale.ROOT).contains(q)
                        && !p.kind.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                shown++;
                boolean installed = WorkshopManager.isInstalled(activity, p.id);
                listBox.addView(buildPluginCard(activity, p, installed, false, shizuku, runtime, ar, onChanged, refresh));
            }
            if (shown == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar,
                        "لا توجد إضافات مطابقة حالياً. يمكنك إضافة مصدر خارجي من تبويب (المصادر).",
                        "No matching plugins. Add a custom source in the Sources tab."));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                empty.setPadding(0, UiKit.dp(activity, 12), 0, UiKit.dp(activity, 12));
                listBox.addView(empty);
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query[0] = s != null ? s.toString() : "";
                populate.run();
            }
        });
        populate.run();
    }

    private static void renderInstalledTab(
            Activity activity,
            LinearLayout host,
            String section,
            ShizukuHelper shizuku,
            GeckoRuntime runtime,
            boolean ar,
            Runnable onChanged,
            Runnable refresh
    ) {
        List<WorkshopManager.WorkshopPlugin> items = WorkshopManager.getInstalledForSection(activity, section);
        if (items.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(Strings.t(ar,
                    "لا توجد إضافات مثبّتة في هذا القسم بعد.",
                    "No plugins installed in this section yet."));
            empty.setTextColor(UiKit.TEXT_SUB);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            empty.setPadding(0, UiKit.dp(activity, 14), 0, UiKit.dp(activity, 14));
            host.addView(empty);
            return;
        }
        for (WorkshopManager.WorkshopPlugin p : items) {
            host.addView(buildPluginCard(activity, p, true, true, shizuku, runtime, ar, onChanged, refresh));
        }
    }

    private static LinearLayout buildPluginCard(
            Activity activity,
            WorkshopManager.WorkshopPlugin p,
            boolean installed,
            boolean installedTab,
            ShizukuHelper shizuku,
            GeckoRuntime runtime,
            boolean ar,
            Runnable onChanged,
            Runnable refresh
    ) {
        LinearLayout card = UiKit.makeCard(activity, 12, 10);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = UiKit.dp(activity, 8);
        card.setLayoutParams(cLp);

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(activity);
        title.setText(Strings.t(ar, p.nameAr, p.nameEn));
        title.setTextColor(UiKit.TEXT_MAIN);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(title);

        TextView badge = UiKit.makePill(activity, p.kind.toUpperCase(Locale.ROOT) + " · v" + p.version,
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 9.5f, 8);
        top.addView(badge);
        card.addView(top);

        TextView desc = new TextView(activity);
        desc.setText(Strings.t(ar, p.descAr, p.descEn));
        desc.setTextColor(UiKit.TEXT_SUB);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        desc.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        card.addView(desc);

        LinearLayout btns = new LinearLayout(activity);
        btns.setOrientation(LinearLayout.HORIZONTAL);

        if (!installedTab) {
            TextView act = UiKit.makePill(activity,
                    installed
                            ? Strings.t(ar, "إعادة التثبيت / تشغيل", "Reinstall / Run")
                            : Strings.t(ar, "تثبيت", "Install"),
                    installed ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
            act.setOnClickListener(v -> {
                act.setText(Strings.t(ar, "جاري التنفيذ...", "Working..."));
                act.setEnabled(false);
                WorkshopManager.installPluginAsync(activity, p, shizuku, runtime, ar, (ok, msg) -> {
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                    if (onChanged != null) onChanged.run();
                    refresh.run();
                });
            });
            btns.addView(act);
        } else {
            if (WorkshopManager.SECTION_SYSTEM.equals(p.section)) {
                TextView runBtn = UiKit.makePill(activity, Strings.t(ar, "تشغيل الآن", "Run Now"),
                        UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.setMarginEnd(UiKit.dp(activity, 6));
                runBtn.setLayoutParams(rLp);
                runBtn.setOnClickListener(v -> WorkshopManager.installPluginAsync(activity, p, shizuku, runtime, ar, (ok, msg) -> {
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                    if (onChanged != null) onChanged.run();
                }));
                btns.addView(runBtn);
            }
            TextView delBtn = UiKit.makePill(activity, Strings.t(ar, "إزالة", "Remove"),
                    UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 11f, 10);
            delBtn.setOnClickListener(v -> {
                WorkshopManager.uninstallPlugin(activity, p, runtime);
                Toast.makeText(activity, Strings.t(ar, "تمت إزالة الإضافة", "Plugin removed"), Toast.LENGTH_SHORT).show();
                if (onChanged != null) onChanged.run();
                refresh.run();
            });
            btns.addView(delBtn);
        }
        card.addView(btns);
        return card;
    }

    private static void renderSourcesTab(
            Activity activity,
            LinearLayout host,
            String section,
            boolean ar,
            Runnable refresh
    ) {
        LinearLayout topBtns = new LinearLayout(activity);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.bottomMargin = UiKit.dp(activity, 10);
        topBtns.setLayoutParams(tbLp);

        TextView syncBtn = UiKit.makePill(activity, Strings.t(ar, "مزامنة الكل", "Sync All"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1.setMarginEnd(UiKit.dp(activity, 5));
        syncBtn.setGravity(Gravity.CENTER);
        syncBtn.setOnClickListener(v -> {
            syncBtn.setText(Strings.t(ar, "جاري المزامنة...", "Syncing..."));
            WorkshopManager.syncAllSourcesAsync(activity, ar, (ok, msg) -> {
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                refresh.run();
            });
        });
        topBtns.addView(syncBtn, b1);

        TextView addBtn = UiKit.makePill(activity, Strings.t(ar, "+ إضافة مصدر", "+ Add Source"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b2.setMarginEnd(UiKit.dp(activity, 5));
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setOnClickListener(v -> showAddSourceDialog(activity, section, ar, refresh));
        topBtns.addView(addBtn, b2);

        TextView impBtn = UiKit.makePill(activity, Strings.t(ar, "استيراد JSON", "Import JSON"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 10);
        LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        impBtn.setGravity(Gravity.CENTER);
        impBtn.setOnClickListener(v -> showImportJsonDialog(activity, ar, refresh));
        topBtns.addView(impBtn, b3);
        host.addView(topBtns);

        TextView tmplBtn = UiKit.makePill(activity,
                Strings.t(ar, "نسخ قالب JSON لإنشاء مصدرك الخاص", "Copy JSON Repo Template"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_PURPLE, 11f, 10);
        tmplBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlLp.bottomMargin = UiKit.dp(activity, 10);
        tmplBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("workshop_template", WorkshopManager.getRepoTemplateJson()));
            Toast.makeText(activity, Strings.t(ar, "تم نسخ قالب JSON", "Repo JSON template copied"), Toast.LENGTH_SHORT).show();
        });
        host.addView(tmplBtn, tlLp);

        List<WorkshopManager.WorkshopSource> sources = WorkshopManager.getSources(activity);
        for (WorkshopManager.WorkshopSource src : sources) {
            LinearLayout card = UiKit.makeCard(activity, 12, 10);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = UiKit.dp(activity, 8);
            card.setLayoutParams(cLp);

            TextView name = new TextView(activity);
            name.setText(src.name + (src.enabled ? "" : Strings.t(ar, " (معطّل)", " (OFF)")));
            name.setTextColor(src.enabled ? UiKit.TEXT_MAIN : UiKit.TEXT_SUB);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            card.addView(name);

            TextView urlTv = new TextView(activity);
            urlTv.setText(src.url + "  ·  [" + src.section + "] (" + src.lastCount + ")");
            urlTv.setTextColor(UiKit.TEXT_SUB);
            urlTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            urlTv.setPadding(0, UiKit.dp(activity, 3), 0, UiKit.dp(activity, 8));
            card.addView(urlTv);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);

            TextView tog = UiKit.makePill(activity,
                    src.enabled ? Strings.t(ar, "تعطيل", "Disable") : Strings.t(ar, "تفعيل", "Enable"),
                    src.enabled ? UiKit.BG_CARD_ALT : UiKit.ACCENT_GREEN,
                    src.enabled ? UiKit.BORDER : Color.TRANSPARENT,
                    src.enabled ? UiKit.TEXT_MAIN : Color.WHITE, 10.5f, 8);
            tog.setOnClickListener(v -> {
                WorkshopManager.toggleSource(activity, src.id, !src.enabled);
                refresh.run();
            });
            row.addView(tog);

            if (!src.builtin) {
                TextView del = UiKit.makePill(activity, Strings.t(ar, "حذف", "Delete"),
                        UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                dLp.setMarginStart(UiKit.dp(activity, 6));
                del.setLayoutParams(dLp);
                del.setOnClickListener(v -> {
                    WorkshopManager.removeSource(activity, src.id);
                    refresh.run();
                });
                row.addView(del);
            }
            card.addView(row);
            host.addView(card);
        }
    }

    private static void showAddSourceDialog(Activity activity, String defaultSection, boolean ar, Runnable refresh) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText nameIn = makeInput(activity, Strings.t(ar, "اسم المصدر (مثلاً: My Repo)", "Source Name"), "");
        EditText urlIn = makeInput(activity, Strings.t(ar, "رابط ملف JSON (https://...)", "JSON Repo URL (https://...)"), "");
        EditText secIn = makeInput(activity, Strings.t(ar, "القسم: all / system / shield / osint / browser", "Section: all / system / shield / osint / browser"), defaultSection);
        EditText tokIn = makeInput(activity, Strings.t(ar, "مفتاح/Token اختياري للمصادر الخاصة", "Optional Auth Token (Private Repos)"), "");

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(nameIn, lp);
        body.addView(urlIn, lp);
        body.addView(secIn, lp);
        body.addView(tokIn, lp);

        TextView save = UiKit.makePill(activity, Strings.t(ar, "حفظ ومزامنة", "Save & Sync"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12.5f, 12);
        save.setGravity(Gravity.CENTER);
        body.addView(save);

        AlertDialog d = UiKit.showStyledModal(activity,
                Strings.t(ar, "إضافة مصدر خارجي / خاص", "Add External / Private Source"),
                null, body, Strings.t(ar, "إلغاء", "Cancel"));
        save.setOnClickListener(v -> {
            String u = urlIn.getText().toString().trim();
            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                Toast.makeText(activity, Strings.t(ar, "أدخل رابط HTTP/HTTPS صحيح", "Enter valid HTTP/HTTPS URL"), Toast.LENGTH_SHORT).show();
                return;
            }
            String sec = secIn.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (sec.isEmpty()) sec = "all";
            WorkshopManager.addCustomSource(activity, nameIn.getText().toString().trim(), u, sec, tokIn.getText().toString().trim());
            d.dismiss();
            WorkshopManager.syncAllSourcesAsync(activity, ar, (ok, msg) -> {
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                refresh.run();
            });
        });
    }

    private static void showImportJsonDialog(Activity activity, boolean ar, Runnable refresh) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText nameIn = makeInput(activity, Strings.t(ar, "اسم الحزمة", "Pack Name"), "Local Pack");
        EditText jsonIn = makeInput(activity, Strings.t(ar, "ألصق محتوى JSON هنا...", "Paste JSON repo content here..."), "");
        jsonIn.setMinLines(5);
        jsonIn.setSingleLine(false);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(nameIn, lp);
        body.addView(jsonIn, lp);

        TextView imp = UiKit.makePill(activity, Strings.t(ar, "استيراد الآن", "Import Now"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 12.5f, 12);
        imp.setGravity(Gravity.CENTER);
        body.addView(imp);

        AlertDialog d = UiKit.showStyledModal(activity,
                Strings.t(ar, "استيراد حزمة JSON محلياً", "Import Local JSON Pack"),
                null, body, Strings.t(ar, "إلغاء", "Cancel"));
        imp.setOnClickListener(v -> {
            try {
                int count = WorkshopManager.importCatalogJsonString(activity, jsonIn.getText().toString(), nameIn.getText().toString());
                d.dismiss();
                Toast.makeText(activity, Strings.t(ar, "تم استيراد " + count + " إضافة", "Imported " + count + " plugins"), Toast.LENGTH_SHORT).show();
                refresh.run();
            } catch (Throwable t) {
                Toast.makeText(activity, "JSON Error: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private static EditText makeInput(Activity activity, String hint, String initial) {
        EditText et = new EditText(activity);
        et.setHint(hint);
        if (initial != null && !initial.isEmpty()) et.setText(initial);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        et.setSingleLine(true);
        et.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 10), UiKit.dp(activity, 12), UiKit.dp(activity, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        et.setBackground(bg);
        return et;
    }
}
