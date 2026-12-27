package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Hardware AES-256-GCM Encrypted Vault:
 * 1) Cryptographic Random Password Generator (auto-saves domain + username/email + password).
 * 2) Automatic browser form login capture & 1-tap autofill bridge.
 * 3) Theft-hardened: FLAG_SECURE window protection, masked passwords, auto-clearing clipboard,
 *    optional PIN verification when App Lock is active, and Panic PIN zeroization.
 * 4) Encrypted Notes Vault for OSINT tokens, keys, and private notes.
 */
public final class EncryptedVaultDialog {

    private static final String VAULT_FILE = "msf_secrets_enc.dat";
    private static final SecureRandom RNG = new SecureRandom();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static long lastUnlockElapsedMs = 0L;

    public static final class LoginEntry {
        public final String id;
        public final String domain;
        public final String url;
        public final String username;
        public final String password;
        public final String updatedAt;

        public LoginEntry(String id, String domain, String url, String username, String password, String updatedAt) {
            this.id = id;
            this.domain = domain;
            this.url = url;
            this.username = username;
            this.password = password;
            this.updatedAt = updatedAt;
        }
    }

    public static final class NoteEntry {
        public final String id;
        public final String title;
        public final String body;
        public final String updatedAt;

        public NoteEntry(String id, String title, String body, String updatedAt) {
            this.id = id;
            this.title = title;
            this.body = body;
            this.updatedAt = updatedAt;
        }
    }

    private EncryptedVaultDialog() {
    }

    public static void wipeAllEncryptedSecrets(Context ctx) {
        if (ctx == null) return;
        File f = new File(ctx.getFilesDir(), VAULT_FILE);
        if (f.exists()) f.delete();
        lastUnlockElapsedMs = 0L;
    }

    public static void autoCaptureFromBrowser(Context ctx, JSONObject obj) {
        if (ctx == null || obj == null) return;
        String rawUrl = obj.optString("url", "");
        String username = obj.optString("username", "").trim();
        String password = obj.optString("password", "");
        if (password.isEmpty() || password.length() > 512) return;
        String domain = extractHost(rawUrl);
        if (domain.isEmpty()) return;

        saveOrUpdateLogin(ctx, domain, rawUrl, username, password);
        boolean ar = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getBoolean("lang_ar", false);
        MAIN.post(() -> Toast.makeText(ctx,
                Strings.t(ar,
                        "تم حفظ بيانات الدخول تلقائياً وبأمان لـ " + domain,
                        "Auto-saved encrypted login for " + domain),
                Toast.LENGTH_SHORT).show());
    }

    public static String generateStrongPassword(int length, boolean upper, boolean digits, boolean symbols) {
        String lowerChars = "abcdefghijkmnopqrstuvwxyz";
        String upperChars = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        String digitChars = "23456789";
        String symChars = "!@#$%^&*-_=+?";

        StringBuilder pool = new StringBuilder(lowerChars);
        List<String> requiredGroups = new ArrayList<>();
        requiredGroups.add(lowerChars);
        if (upper) {
            pool.append(upperChars);
            requiredGroups.add(upperChars);
        }
        if (digits) {
            pool.append(digitChars);
            requiredGroups.add(digitChars);
        }
        if (symbols) {
            pool.append(symChars);
            requiredGroups.add(symChars);
        }

        char[] out = new char[Math.max(8, Math.min(64, length))];
        int idx = 0;
        for (String grp : requiredGroups) {
            if (idx < out.length) {
                out[idx++] = grp.charAt(RNG.nextInt(grp.length()));
            }
        }
        for (; idx < out.length; idx++) {
            out[idx] = pool.charAt(RNG.nextInt(pool.length()));
        }
        // Fisher-Yates shuffle
        for (int i = out.length - 1; i > 0; i--) {
            int j = RNG.nextInt(i + 1);
            char tmp = out[i];
            out[i] = out[j];
            out[j] = tmp;
        }
        return new String(out);
    }

    public static void showDialog(
            Activity activity,
            String activeUrl,
            boolean ar
    ) {
        if (SecurityBackupHelper.isLockEnabled(activity)
                && SecurityBackupHelper.hasPin(activity)
                && System.currentTimeMillis() - lastUnlockElapsedMs > 180_000L) {
            promptVaultPinGate(activity, ar, () -> {
                lastUnlockElapsedMs = System.currentTimeMillis();
                openUnlockedDialog(activity, activeUrl, ar);
            });
            return;
        }
        openUnlockedDialog(activity, activeUrl, ar);
    }

    private static void promptVaultPinGate(Activity activity, boolean ar, Runnable onUnlock) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);

        EditText pinEt = makeInput(activity, Strings.t(ar, "أدخل رمز PIN لفتح الخزنة المشفرة", "Enter Vault PIN to decrypt secrets"), true);
        pinEt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        box.addView(pinEt);

        final AlertDialog[] holder = new AlertDialog[1];
        TextView unlockBtn = UiKit.makePill(activity, Strings.t(ar, "فتح الخزنة (AES-256)", "Decrypt & Open"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        unlockBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        uLp.topMargin = UiKit.dp(activity, 10);
        unlockBtn.setOnClickListener(v -> {
            String entered = pinEt.getText().toString().trim();
            if (SecurityBackupHelper.verifyDecoyPin(activity, entered)) {
                SecurityBackupHelper.performEmergencyPanicWipe(activity);
                Toast.makeText(activity, Strings.t(ar, "تم التنظيف الطارئ!", "Vault wiped."), Toast.LENGTH_SHORT).show();
                if (holder[0] != null) holder[0].dismiss();
                return;
            }
            if (SecurityBackupHelper.verifyPin(activity, entered)) {
                if (holder[0] != null) holder[0].dismiss();
                onUnlock.run();
            } else {
                Toast.makeText(activity, Strings.t(ar, "رمز PIN غير صحيح", "Invalid PIN"), Toast.LENGTH_SHORT).show();
            }
        });
        box.addView(unlockBtn, uLp);

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "تأكيد الهوية (Anti-Theft Gate)", "Vault Security Check"),
                Strings.t(ar, "كلمات المرور محمية بتشفير العتاد AES-256-GCM وحجب التصوير",
                        "Protected by hardware AES-256-GCM + anti-screenshot FLAG_SECURE"),
                box,
                Strings.t(ar, "إلغاء", "Cancel")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void openUnlockedDialog(Activity activity, String activeUrl, boolean ar) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] subTab = {0}; // 0=Logins & Random Generator, 1=Encrypted Notes
        final String[] searchQuery = {""};
        final int[] genLen = {16};
        final boolean[] genSym = {true};
        final String[] currentGenerated = {generateStrongPassword(16, true, true, true)};
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView tabPass = UiKit.makePill(activity, Strings.t(ar, "الحسابات والمولد الذكي", "Logins & Generator"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        TextView tabNotes = UiKit.makePill(activity, Strings.t(ar, "ملاحظات مشفرة", "Encrypted Notes"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11.5f, 10);
        LinearLayout.LayoutParams tp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tp1.setMarginEnd(UiKit.dp(activity, 6));
        tabPass.setGravity(Gravity.CENTER);
        tabNotes.setGravity(Gravity.CENTER);
        tabRow.addView(tabPass, tp1);
        tabRow.addView(tabNotes, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            tabPass.setBackground(UiKit.rippleRound(activity,
                    subTab[0] == 0 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    subTab[0] == 0 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            tabPass.setTextColor(subTab[0] == 0 ? Color.WHITE : UiKit.TEXT_SUB);
            tabNotes.setBackground(UiKit.rippleRound(activity,
                    subTab[0] == 1 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    subTab[0] == 1 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            tabNotes.setTextColor(subTab[0] == 1 ? Color.WHITE : UiKit.TEXT_SUB);

            host.removeAllViews();
            if (subTab[0] == 0) {
                buildPasswordsTab(activity, host, activeUrl, ar, genLen, genSym, currentGenerated, searchQuery, holder, rebuild[0]);
            } else {
                buildNotesTab(activity, host, ar, rebuild[0]);
            }
        };

        tabPass.setOnClickListener(v -> {
            subTab[0] = 0;
            rebuild[0].run();
        });
        tabNotes.setOnClickListener(v -> {
            subTab[0] = 1;
            rebuild[0].run();
        });

        rebuild[0].run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "الخزنة المشفرة ومولد كلمات المرور", "AES-256 Password & Notes Vault"),
                Strings.t(ar, "توليد عشوائي آمن، حفظ تلقائي للمواقع والإيميلات، ومحو الحافظة تلقائياً",
                        "Hardware keystore encrypted logins, auto-capture, autofill, & zero-leak notes"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildPasswordsTab(
            Activity activity,
            LinearLayout host,
            String activeUrl,
            boolean ar,
            int[] genLen,
            boolean[] genSym,
            String[] currentGenerated,
            String[] searchQuery,
            AlertDialog[] holder,
            Runnable rebuild
    ) {
        String activeHost = extractHost(activeUrl);

        // Generator & Auto-Save Card
        LinearLayout genCard = UiKit.makeCard(activity, 14, 12);
        TextView gh = new TextView(activity);
        gh.setText(Strings.t(ar, "مولد كلمات المرور العشوائي والحفظ التلقائي", "Random Generator & Auto-Save"));
        gh.setTextColor(UiKit.ACCENT_GREEN);
        gh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        gh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        gh.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        genCard.addView(gh);

        EditText siteEt = makeInput(activity, Strings.t(ar, "الموقع / النطاق (مثال github.com)", "Site / Domain (e.g. github.com)"), false);
        if (!activeHost.isEmpty()) siteEt.setText(activeHost);
        genCard.addView(siteEt);

        EditText userEt = makeInput(activity, Strings.t(ar, "اسم المستخدم أو الإيميل", "Username or Email"), false);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        uLp.topMargin = UiKit.dp(activity, 6);
        genCard.addView(userEt, uLp);

        EditText passEt = makeInput(activity, Strings.t(ar, "كلمة المرور", "Password"), false);
        passEt.setTypeface(Typeface.MONOSPACE);
        passEt.setText(currentGenerated[0]);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = UiKit.dp(activity, 6);
        genCard.addView(passEt, pLp);

        // Length & Symbols selector row
        LinearLayout optsRow = new LinearLayout(activity);
        optsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        oLp.topMargin = UiKit.dp(activity, 8);
        int[] lengths = {12, 16, 24, 32};
        for (int len : lengths) {
            boolean sel = genLen[0] == len;
            TextView pill = UiKit.makePill(activity, String.valueOf(len),
                    sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    sel ? Color.TRANSPARENT : UiKit.BORDER,
                    sel ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 8);
            pill.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(UiKit.dp(activity, 4));
            pill.setOnClickListener(v -> {
                genLen[0] = len;
                currentGenerated[0] = generateStrongPassword(len, true, true, genSym[0]);
                rebuild.run();
            });
            optsRow.addView(pill, lp);
        }
        TextView symBtn = UiKit.makePill(activity, genSym[0] ? "#&! ON" : "No Sym",
                genSym[0] ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                genSym[0] ? Color.TRANSPARENT : UiKit.BORDER,
                genSym[0] ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 8);
        symBtn.setGravity(Gravity.CENTER);
        symBtn.setOnClickListener(v -> {
            genSym[0] = !genSym[0];
            currentGenerated[0] = generateStrongPassword(genLen[0], true, true, genSym[0]);
            rebuild.run();
        });
        optsRow.addView(symBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f));
        genCard.addView(optsRow, oLp);

        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = UiKit.dp(activity, 8);

        TextView randOnlyBtn = UiKit.makePill(activity, Strings.t(ar, "توليد جديد", "Re-Roll"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 9);
        randOnlyBtn.setGravity(Gravity.CENTER);
        randOnlyBtn.setOnClickListener(v -> {
            String np = generateStrongPassword(genLen[0], true, true, genSym[0]);
            currentGenerated[0] = np;
            passEt.setText(np);
        });
        LinearLayout.LayoutParams r1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f);
        r1.setMarginEnd(UiKit.dp(activity, 5));
        actionRow.addView(randOnlyBtn, r1);

        TextView genSaveBtn = UiKit.makePill(activity, Strings.t(ar, "توليد وحفظ + نسخ", "Generate & Auto-Save"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        genSaveBtn.setGravity(Gravity.CENTER);
        genSaveBtn.setOnClickListener(v -> {
            String site = siteEt.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (site.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "أدخل اسم الموقع أولاً", "Enter site domain first"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (site.startsWith("http")) {
                String h = extractHost(site);
                if (!h.isEmpty()) site = h;
            }
            String usr = userEt.getText().toString().trim();
            String pw = passEt.getText().toString();
            if (pw.isEmpty()) {
                pw = generateStrongPassword(genLen[0], true, true, genSym[0]);
                passEt.setText(pw);
            }
            currentGenerated[0] = pw;
            String urlToStore = (!activeUrl.isEmpty() && activeUrl.contains(site)) ? activeUrl : ("https://" + site);
            saveOrUpdateLogin(activity, site, urlToStore, usr, pw);
            copyWithAutoWipe(activity, pw, ar);
            if (PortalPrivacyShield.hasActivePort() && !activeHost.isEmpty() && activeHost.equals(site)) {
                sendAutofillToBrowser(usr, pw);
            }
            Toast.makeText(activity, Strings.t(ar, "تم الحفظ المشفر ونسخ كلمة المرور", "Saved encrypted & copied"), Toast.LENGTH_SHORT).show();
            rebuild.run();
        });
        actionRow.addView(genSaveBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.8f));
        genCard.addView(actionRow, aLp);
        host.addView(genCard);

        // Search Saved Accounts
        EditText searchEt = makeInput(activity, Strings.t(ar, "بحث في الحسابات المحفوظة...", "Search saved logins..."), false);
        searchEt.setText(searchQuery[0]);
        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);

        Runnable renderList = () -> {
            listHost.removeAllViews();
            List<LoginEntry> all = loadLogins(activity);
            String q = searchQuery[0].toLowerCase(Locale.ROOT).trim();
            List<LoginEntry> filtered = new ArrayList<>();
            for (LoginEntry e : all) {
                if (q.isEmpty()
                        || e.domain.toLowerCase(Locale.ROOT).contains(q)
                        || e.username.toLowerCase(Locale.ROOT).contains(q)) {
                    if (!activeHost.isEmpty() && e.domain.equalsIgnoreCase(activeHost)) {
                        filtered.add(0, e);
                    } else {
                        filtered.add(e);
                    }
                }
            }
            if (filtered.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar,
                        "لا توجد كلمات مرور محفوظة. عند التسجيل بأي موقع في المتصفح أو التوليد هنا سيتم الحفظ تلقائياً.",
                        "No saved logins yet. Log in inside Portal or generate above to auto-save."));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                empty.setPadding(UiKit.dp(activity, 4), UiKit.dp(activity, 6), 0, UiKit.dp(activity, 6));
                listHost.addView(empty);
                return;
            }
            for (LoginEntry e : filtered) {
                LinearLayout card = UiKit.makeCard(activity, 12, 11);
                boolean matchSite = !activeHost.isEmpty() && e.domain.equalsIgnoreCase(activeHost);
                TextView domTv = new TextView(activity);
                domTv.setText(e.domain + (matchSite ? Strings.t(ar, "  [الموقع الحالي]", "  [ACTIVE SITE]") : ""));
                domTv.setTextColor(matchSite ? UiKit.ACCENT_GREEN : UiKit.TEXT_MAIN);
                domTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                domTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                card.addView(domTv);

                TextView userTv = new TextView(activity);
                userTv.setText((e.username.isEmpty() ? "(no username)" : e.username) + "  |  " + e.updatedAt);
                userTv.setTextColor(UiKit.TEXT_SUB);
                userTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                card.addView(userTv);

                final boolean[] revealed = {false};
                TextView passTv = new TextView(activity);
                passTv.setText("PW: ••••••••••••");
                passTv.setTextColor(UiKit.ACCENT_BLUE);
                passTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                passTv.setTypeface(Typeface.MONOSPACE);
                passTv.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 6));
                card.addView(passTv);

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);

                TextView bRev = UiKit.makePill(activity, Strings.t(ar, "إظهار", "Reveal"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 10.5f, 999);
                bRev.setOnClickListener(v -> {
                    revealed[0] = !revealed[0];
                    passTv.setText(revealed[0] ? ("PW: " + e.password) : "PW: ••••••••••••");
                    bRev.setText(revealed[0] ? Strings.t(ar, "إخفاء", "Hide") : Strings.t(ar, "إظهار", "Reveal"));
                });
                LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                l1.setMarginEnd(UiKit.dp(activity, 5));
                row.addView(bRev, l1);

                TextView bCopy = UiKit.makePill(activity, Strings.t(ar, "نسخ", "Copy"),
                        UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 10.5f, 999);
                bCopy.setOnClickListener(v -> copyWithAutoWipe(activity, e.password, ar));
                LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                l2.setMarginEnd(UiKit.dp(activity, 5));
                row.addView(bCopy, l2);

                if (PortalPrivacyShield.hasActivePort()) {
                    TextView bFill = UiKit.makePill(activity, Strings.t(ar, "تعبئة تلقائية", "Autofill"),
                            UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 10.5f, 999);
                    bFill.setOnClickListener(v -> {
                        sendAutofillToBrowser(e.username, e.password);
                        Toast.makeText(activity, Strings.t(ar, "تم تعبئة الحقول في الصفحة", "Autofilled active tab"), Toast.LENGTH_SHORT).show();
                        if (holder[0] != null) holder[0].dismiss();
                    });
                    LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    l3.setMarginEnd(UiKit.dp(activity, 5));
                    row.addView(bFill, l3);
                }

                TextView bDel = UiKit.makePill(activity, Strings.t(ar, "حذف", "Del"),
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 10.5f, 999);
                bDel.setOnClickListener(v -> {
                    deleteLoginById(activity, e.id);
                    rebuild.run();
                });
                row.addView(bDel);

                card.addView(row);
                listHost.addView(card);
            }
        };

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery[0] = s != null ? s.toString() : "";
                renderList.run();
            }
        });

        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        host.addView(searchEt, sLp);
        host.addView(listHost);
        renderList.run();
    }

    private static void buildNotesTab(Activity activity, LinearLayout host, boolean ar, Runnable rebuild) {
        LinearLayout addCard = UiKit.makeCard(activity, 14, 12);
        TextView h = new TextView(activity);
        h.setText(Strings.t(ar, "إضافة ملاحظة أو مفتاح سري مشفّر (AES-256)", "New AES-256 Encrypted Note / Secret"));
        h.setTextColor(UiKit.ACCENT_PURPLE);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        h.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        addCard.addView(h);

        EditText titleEt = makeInput(activity, Strings.t(ar, "العنوان (مثال: SSH Key / Backup)", "Title (e.g. API Key / OSINT Lead)"), false);
        addCard.addView(titleEt);

        EditText bodyEt = makeInput(activity, Strings.t(ar, "النص المشفر...", "Secret text..."), false);
        bodyEt.setSingleLine(false);
        bodyEt.setMinLines(3);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = UiKit.dp(activity, 6);
        addCard.addView(bodyEt, bLp);

        TextView saveBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ الملاحظة مشفرة", "Save Encrypted Note"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        saveBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = UiKit.dp(activity, 8);
        saveBtn.setOnClickListener(v -> {
            String t = titleEt.getText().toString().trim();
            String b = bodyEt.getText().toString().trim();
            if (t.isEmpty() || b.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "أدخل العنوان والمحتوى", "Enter title and note body"), Toast.LENGTH_SHORT).show();
                return;
            }
            saveNote(activity, t, b);
            Toast.makeText(activity, Strings.t(ar, "تم التشفير والحفظ", "Note encrypted & saved"), Toast.LENGTH_SHORT).show();
            rebuild.run();
        });
        addCard.addView(saveBtn, sbLp);
        host.addView(addCard);

        List<NoteEntry> notes = loadNotes(activity);
        if (notes.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(Strings.t(ar, "لا توجد ملاحظات مشفرة بعد.", "No encrypted notes stored yet."));
            empty.setTextColor(UiKit.TEXT_SUB);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            host.addView(empty);
        } else {
            for (NoteEntry n : notes) {
                LinearLayout card = UiKit.makeCard(activity, 12, 11);
                TextView nt = new TextView(activity);
                nt.setText(n.title + "  (" + n.updatedAt + ")");
                nt.setTextColor(UiKit.TEXT_MAIN);
                nt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                nt.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                card.addView(nt);

                final boolean[] open = {false};
                TextView nb = new TextView(activity);
                nb.setText("••••••••••••••••");
                nb.setTextColor(UiKit.TEXT_SUB);
                nb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                nb.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 6));
                card.addView(nb);

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                TextView rev = UiKit.makePill(activity, Strings.t(ar, "كشف", "Reveal"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 10.5f, 999);
                rev.setOnClickListener(v -> {
                    open[0] = !open[0];
                    nb.setText(open[0] ? n.body : "••••••••••••••••");
                });
                LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                l1.setMarginEnd(UiKit.dp(activity, 6));
                row.addView(rev, l1);

                TextView cp = UiKit.makePill(activity, Strings.t(ar, "نسخ", "Copy"),
                        UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 10.5f, 999);
                cp.setOnClickListener(v -> copyWithAutoWipe(activity, n.body, ar));
                LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                l2.setMarginEnd(UiKit.dp(activity, 6));
                row.addView(cp, l2);

                TextView dl = UiKit.makePill(activity, Strings.t(ar, "حذف", "Del"),
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 10.5f, 999);
                dl.setOnClickListener(v -> {
                    deleteNoteById(activity, n.id);
                    rebuild.run();
                });
                row.addView(dl);

                card.addView(row);
                host.addView(card);
            }
        }
    }

    private static void sendAutofillToBrowser(String username, String password) {
        try {
            JSONObject msg = new JSONObject();
            msg.put("type", "autofill_login");
            msg.put("username", username != null ? username : "");
            msg.put("password", password != null ? password : "");
            PortalPrivacyShield.sendBridgeMessage(msg);
        } catch (Throwable ignored) {
        }
    }

    private static void copyWithAutoWipe(Activity activity, String secret, boolean ar) {
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("msf_secret", secret));
            PrivacySecuritySuite.scheduleClipboardWipe(activity);
            Toast.makeText(activity, Strings.t(ar, "تم النسخ (سيُمسح تلقائياً للحماية)", "Copied (auto-wipe armed)"), Toast.LENGTH_SHORT).show();
        }
    }

    public static synchronized JSONObject loadVaultRoot(Context ctx) {
        File f = new File(ctx.getFilesDir(), VAULT_FILE);
        if (!f.exists()) return new JSONObject();
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            String plain = EncryptedCryptoBox.decrypt(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            return new JSONObject(plain);
        } catch (Throwable ignored) {
            return new JSONObject();
        }
    }

    public static synchronized void saveVaultRoot(Context ctx, JSONObject root) {
        try {
            String cipher = EncryptedCryptoBox.encrypt(root.toString());
            File f = new File(ctx.getFilesDir(), VAULT_FILE);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(cipher.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized List<LoginEntry> loadLogins(Context ctx) {
        List<LoginEntry> out = new ArrayList<>();
        JSONObject root = loadVaultRoot(ctx);
        JSONArray arr = root.optJSONArray("logins");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            out.add(new LoginEntry(
                    o.optString("id"),
                    o.optString("domain"),
                    o.optString("url"),
                    o.optString("username"),
                    o.optString("password"),
                    o.optString("updatedAt")
            ));
        }
        return out;
    }

    public static synchronized void saveOrUpdateLogin(
            Context ctx, String domain, String url, String username, String password
    ) {
        JSONObject root = loadVaultRoot(ctx);
        JSONArray arr = root.optJSONArray("logins");
        JSONArray next = new JSONArray();
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        try {
            JSONObject entry = new JSONObject();
            entry.put("id", "lg_" + System.currentTimeMillis());
            entry.put("domain", domain);
            entry.put("url", url);
            entry.put("username", username);
            entry.put("password", password);
            entry.put("updatedAt", ts);
            next.put(entry);

            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    boolean sameDom = o.optString("domain", "").equalsIgnoreCase(domain);
                    boolean sameUsr = o.optString("username", "").equalsIgnoreCase(username);
                    if (!(sameDom && sameUsr)) {
                        next.put(o);
                    }
                }
            }
            root.put("logins", next);
            saveVaultRoot(ctx, root);
        } catch (Throwable ignored) {
        }
    }

    private static synchronized void deleteLoginById(Context ctx, String id) {
        JSONObject root = loadVaultRoot(ctx);
        JSONArray arr = root.optJSONArray("logins");
        if (arr == null) return;
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) next.put(o);
        }
        try {
            root.put("logins", next);
            saveVaultRoot(ctx, root);
        } catch (Throwable ignored) {
        }
    }

    private static synchronized List<NoteEntry> loadNotes(Context ctx) {
        List<NoteEntry> out = new ArrayList<>();
        JSONObject root = loadVaultRoot(ctx);
        JSONArray arr = root.optJSONArray("notes");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            out.add(new NoteEntry(
                    o.optString("id"),
                    o.optString("title"),
                    o.optString("body"),
                    o.optString("updatedAt")
            ));
        }
        return out;
    }

    private static synchronized void saveNote(Context ctx, String title, String body) {
        JSONObject root = loadVaultRoot(ctx);
        JSONArray arr = root.optJSONArray("notes");
        JSONArray next = new JSONArray();
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        try {
            JSONObject entry = new JSONObject();
            entry.put("id", "nt_" + System.currentTimeMillis());
            entry.put("title", title);
            entry.put("body", body);
            entry.put("updatedAt", ts);
            next.put(entry);
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) next.put(arr.optJSONObject(i));
            }
            root.put("notes", next);
            saveVaultRoot(ctx, root);
        } catch (Throwable ignored) {
        }
    }

    private static synchronized void deleteNoteById(Context ctx, String id) {
        JSONObject root = loadVaultRoot(ctx);
        JSONArray arr = root.optJSONArray("notes");
        if (arr == null) return;
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) next.put(o);
        }
        try {
            root.put("notes", next);
            saveVaultRoot(ctx, root);
        } catch (Throwable ignored) {
        }
    }

    private static EditText makeInput(Context ctx, String hint, boolean singleLine) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setSingleLine(singleLine);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 9));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 9);
        et.setPadding(p, p, p, p);
        return et;
    }

    private static String extractHost(String raw) {
        if (raw == null || !raw.startsWith("http")) return "";
        try {
            String h = Uri.parse(raw).getHost();
            if (h == null) return "";
            h = h.toLowerCase(Locale.ROOT);
            if ("127.0.0.1".equals(h) || "localhost".equals(h)) return "";
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (Throwable ignored) {
            return "";
        }
    }
}
