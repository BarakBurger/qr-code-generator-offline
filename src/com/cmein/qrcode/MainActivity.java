package com.cmein.qrcode;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The one screen: pick what the code should do, fill the form, watch the code
 * appear, then save or share it.
 *
 * <p>Read top to bottom: the kind of code, the fields for that kind, the code
 * itself with the exact text it carries, then the two actions. The code is
 * redrawn on every keystroke, while a field only complains once the person has
 * moved on from it.
 */
public class MainActivity extends Activity {

    private static final String TAG = "QrCode";
    private static final int REQUEST_SAVE = 1;

    /** How wide a saved PNG should be, in pixels, before rounding to whole modules. */
    private static final int SAVED_WIDTH = 1280;

    private static final QrCode.Ecc[] LEVELS = {
            QrCode.Ecc.LOW, QrCode.Ecc.MEDIUM, QrCode.Ecc.QUARTILE, QrCode.Ecc.HIGH};
    private static final String[] LEVEL_LABELS = {"7%", "15%", "25%", "30%"};

    private Design d;

    private Payload.Kind kind = Payload.Kind.LINK;
    private QrCode.Ecc ecc = QrCode.Ecc.MEDIUM;
    private final Map<Payload.Kind, Map<String, String>> entries =
            new EnumMap<>(Payload.Kind.class);

    private LinearLayout root, formCard, formFields, previewHolder;
    private FlowRow kindChips, levelChips;
    private ImageView preview;
    private TextView formHeading, previewNote, previewFacts, payloadLine,
            saveButton, shareButton;

    private final Map<String, EditText> inputs = new LinkedHashMap<>();
    private final Map<String, TextView> fieldErrors = new LinkedHashMap<>();
    private final Map<String, TextView> fieldLabels = new LinkedHashMap<>();
    /** Fields the person has already moved on from, so complaints are not early. */
    private final Set<String> settled = new HashSet<>();

    private QrCode code;
    private String payload = "";
    private File pendingSave;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        d = new Design(this);
        for (Payload.Kind each : Payload.Kind.values()) {
            entries.put(each, Payload.defaults(each));
        }
        restore(state);
        build();
        showForm();
    }

    // --- the screen -----------------------------------------------------------

    private void build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(d.background);
        scroll.setClipToPadding(false);

        root = d.column();
        root.setPadding(d.dp(Design.XL), d.dp(Design.XL), d.dp(Design.XL), d.dp(Design.XXL));
        scroll.addView(root);
        setContentView(scroll);

        dressSystemBars();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            applyInsets(insets);
            return insets;
        });

        addHeader();
        addKindChooser();
        addForm();
        addPreview();
        addActions();
        addSmallPrint();
    }

    /**
     * Keeps every control clear of the status bar, a camera cutout, the gesture
     * bar and the keyboard.
     *
     * <p>The keyboard is the part that is easy to get wrong now: an app drawn
     * edge to edge no longer has its window resized for the keyboard, whatever
     * windowSoftInputMode says, so the inset has to be added as padding or the
     * keyboard sits on top of the field being typed into.
     */
    private void applyInsets(WindowInsets insets) {
        int left, top, right, bottom;
        if (Build.VERSION.SDK_INT >= 30) {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            left = bars.left;
            top = bars.top;
            right = bars.right;
            bottom = bars.bottom;
        } else {
            left = insets.getSystemWindowInsetLeft();
            top = insets.getSystemWindowInsetTop();
            right = insets.getSystemWindowInsetRight();
            bottom = insets.getSystemWindowInsetBottom();
        }
        root.setPadding(d.dp(Design.XL) + left, d.dp(Design.XL) + top,
                d.dp(Design.XL) + right, d.dp(Design.XXL) + bottom);
    }

    /**
     * From Android 16, an app targeting API 36 is always drawn edge to edge and
     * the status and navigation bar colours are ignored, so the page background
     * shows through. All that is left to set is whether the bar icons are drawn
     * dark, which they must be over the light theme and light over the dark one.
     */
    private void dressSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController bars = getWindow().getInsetsController();
            if (bars != null) {
                int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                bars.setSystemBarsAppearance(d.dark ? 0 : lightBars, lightBars);
            }
            return;
        }
        getWindow().setStatusBarColor(d.background);
        getWindow().setNavigationBarColor(d.background);
        if (!d.dark) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
    }

    private void addHeader() {
        LinearLayout brand = d.row();
        brand.addView(d.icon(R.drawable.ic_qr, d.accentInk, 20));
        TextView name = d.overline("QR Maker");
        name.setTextColor(d.accentInk);
        name.setPadding(d.dp(Design.SM), 0, 0, 0);
        brand.addView(name);
        root.addView(brand);

        root.addView(d.display("Make a QR code"), d.fill(Design.SM));
        root.addView(d.body("Everything happens on this phone. No network call, no account,"
                + " nothing to sign in to."), d.fill(Design.SM));
    }

    private void addKindChooser() {
        root.addView(d.overline("What the code does"), d.fill(Design.XL));
        kindChips = new FlowRow(this, d.dp(Design.SM));
        for (Payload.Kind each : Payload.Kind.values()) {
            kindChips.addView(d.chip(each.chip, each == kind, () -> pickKind(each)));
        }
        root.addView(kindChips, d.fill(Design.MD));
    }

    private void addForm() {
        formCard = d.card();
        formHeading = d.title(kind.title);
        formCard.addView(formHeading);
        formFields = d.column();
        formCard.addView(formFields, d.fill(Design.XS));
        root.addView(formCard, d.fill(Design.LG));
    }

    private void addPreview() {
        LinearLayout card = d.card();
        card.addView(d.overline("The code"));

        // Hard white, with its own quiet zone, whatever the theme. A scanner
        // needs dark on light and a light border; an inverted code does not read.
        previewHolder = d.column();
        previewHolder.setBackground(d.shape(Color.WHITE, d.border, 14));
        previewHolder.setPadding(d.dp(Design.MD), d.dp(Design.MD),
                d.dp(Design.MD), d.dp(Design.MD));
        previewHolder.setGravity(Gravity.CENTER);

        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setContentDescription("The QR code for what you filled in");
        previewHolder.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, d.dp(260)));
        card.addView(previewHolder, d.fill(Design.MD));

        previewNote = d.body("");
        previewNote.setGravity(Gravity.CENTER);
        previewNote.setPadding(d.dp(Design.LG), d.dp(Design.XXL),
                d.dp(Design.LG), d.dp(Design.XXL));
        previewNote.setBackground(d.shape(d.surfaceSunken, d.border, 14));
        card.addView(previewNote, d.fill(Design.MD));

        previewFacts = d.caption("");
        card.addView(previewFacts, d.fill(Design.MD));

        payloadLine = d.mono("");
        payloadLine.setMaxLines(3);
        payloadLine.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(payloadLine, d.fill(Design.XS));

        card.addView(d.fieldLabel("Error correction"), d.fill(Design.LG));
        levelChips = new FlowRow(this, d.dp(Design.SM));
        card.addView(levelChips, d.fill(Design.SM));
        drawLevelChips();
        card.addView(d.helper("How much of the code can be damaged and still read. More"
                + " correction makes a denser code, which needs to be printed bigger."),
                d.fill(Design.SM));

        root.addView(card, d.fill(Design.LG));
    }

    private void drawLevelChips() {
        levelChips.removeAllViews();
        for (int i = 0; i < LEVELS.length; i++) {
            QrCode.Ecc level = LEVELS[i];
            levelChips.addView(d.chip(LEVEL_LABELS[i], level == ecc, () -> {
                ecc = level;
                drawLevelChips();
                refresh();
            }));
        }
    }

    private void addActions() {
        saveButton = d.primaryButton("Save as PNG", this::save);
        root.addView(saveButton, d.fill(Design.LG));
        shareButton = d.secondaryButton("Share", this::share);
        root.addView(shareButton, d.fill(Design.SM));
    }

    private void addSmallPrint() {
        root.addView(d.helper("The code is drawn here and nowhere else. Saving writes a PNG"
                + " where you choose; sharing hands that one file to the app you pick."),
                d.fill(Design.XL));
    }

    // --- the form -------------------------------------------------------------

    private void pickKind(Payload.Kind picked) {
        if (picked == kind) {
            return;
        }
        kind = picked;
        settled.clear();
        kindChips.removeAllViews();
        for (Payload.Kind each : Payload.Kind.values()) {
            kindChips.addView(d.chip(each.chip, each == kind, () -> pickKind(each)));
        }
        showForm();
    }

    /** Rebuilds the fields for the kind in hand, keeping what was typed before. */
    private void showForm() {
        formHeading.setText(kind.title);
        formFields.removeAllViews();
        inputs.clear();
        fieldErrors.clear();
        fieldLabels.clear();

        Map<String, String> values = entries.get(kind);
        List<Payload.Field> fields = Payload.fields(kind);
        for (Payload.Field field : fields) {
            switch (field.shape) {
                case CHOICE:
                    addChoiceField(field, values);
                    break;
                case SWITCH:
                    addToggleField(field, values);
                    break;
                default:
                    addTextField(field, values);
            }
        }
        refresh();
    }

    private void addTextField(Payload.Field field, Map<String, String> values) {
        TextView label = d.fieldLabel(label(field, values));
        formFields.addView(label, d.fill(Design.LG));
        fieldLabels.put(field.key, label);

        EditText input = d.input(field.inputType, field.hint);
        input.setText(values.get(field.key));
        input.setSelection(input.getText().length());
        input.setContentDescription(label(field, values));
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void afterTextChanged(Editable text) {
                values.put(field.key, text.toString());
                // The code follows every keystroke. The complaint does not: it
                // waits until the person has moved on from the field.
                if (settled.contains(field.key)) {
                    showProblem(field);
                }
                refresh();
            }

            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }
        });
        input.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                settled.add(field.key);
                showProblem(field);
            }
        });
        formFields.addView(input, d.fill(Design.SM));
        inputs.put(field.key, input);

        TextView error = d.error();
        formFields.addView(error, d.fill(Design.XS));
        fieldErrors.put(field.key, error);

        if (field.helper != null) {
            formFields.addView(d.helper(field.helper), d.fill(Design.XS));
        }
    }

    private void addChoiceField(Payload.Field field, Map<String, String> values) {
        formFields.addView(d.fieldLabel(field.label), d.fill(Design.LG));
        FlowRow row = new FlowRow(this, d.dp(Design.SM));
        drawChoiceChips(row, field, values);
        formFields.addView(row, d.fill(Design.SM));
        if (field.helper != null) {
            formFields.addView(d.helper(field.helper), d.fill(Design.SM));
        }
    }

    private void drawChoiceChips(FlowRow row, Payload.Field field,
                                 Map<String, String> values) {
        row.removeAllViews();
        String chosen = Payload.choice(values, field.key, field.values[0]);
        for (int i = 0; i < field.values.length; i++) {
            String value = field.values[i];
            row.addView(d.chip(field.labels[i], value.equals(chosen), () -> {
                values.put(field.key, value);
                drawChoiceChips(row, field, values);
                // A changed security type changes what counts as a good password.
                for (Payload.Field other : Payload.fields(kind)) {
                    if (settled.contains(other.key)) {
                        showProblem(other);
                    }
                }
                refresh();
            }));
        }
    }

    private void addToggleField(Payload.Field field, Map<String, String> values) {
        CheckBox box = new CheckBox(this);
        box.setText(field.label);
        box.setTextColor(d.ink);
        box.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Design.BODY);
        box.setMinHeight(d.dp(Design.TOUCH));
        box.setPadding(d.dp(Design.SM), 0, 0, 0);
        box.setButtonTintList(android.content.res.ColorStateList.valueOf(d.accentInk));
        box.setChecked("true".equals(values.get(field.key)));
        box.setOnCheckedChangeListener((v, checked) -> {
            values.put(field.key, checked ? "true" : "false");
            refresh();
        });
        formFields.addView(box, d.fill(Design.LG));
        if (field.helper != null) {
            formFields.addView(d.helper(field.helper), d.fill(Design.XS));
        }
    }

    /** The asterisk follows what is actually required right now, not the field type. */
    private String label(Payload.Field field, Map<String, String> values) {
        return Payload.requiredNow(field, values) ? field.label + " *" : field.label;
    }

    private void refreshLabels(Map<String, String> values) {
        for (Payload.Field field : Payload.fields(kind)) {
            TextView label = fieldLabels.get(field.key);
            if (label != null) {
                label.setText(label(field, values));
            }
        }
    }

    /** Shows or clears this field's complaint, naming the cause and the fix. */
    private void showProblem(Payload.Field field) {
        TextView error = fieldErrors.get(field.key);
        EditText input = inputs.get(field.key);
        if (error == null || input == null) {
            return;
        }
        String problem = Payload.problem(kind, field, entries.get(kind));
        boolean show = problem != null && settled.contains(field.key);
        error.setText(show ? problem : "");
        error.setVisibility(show ? View.VISIBLE : View.GONE);
        d.markInvalid(input, show);
    }

    // --- drawing the code -----------------------------------------------------

    /** Re-encodes and redraws from whatever is in the form right now. */
    private void refresh() {
        Map<String, String> values = entries.get(kind);
        refreshLabels(values);
        if (!Payload.complete(kind, values)) {
            showNoCode(firstMissing(values));
            return;
        }
        payload = Payload.build(kind, values);
        try {
            code = QrCode.encode(payload, ecc);
        } catch (IllegalArgumentException e) {
            showNoCode("That is too long for one QR code at " + percent(ecc)
                    + " error correction. Shorten it, or choose 7%.");
            return;
        }

        Bitmap bitmap = QrImage.bitmap(code, 1);
        BitmapDrawable drawable = new BitmapDrawable(getResources(), bitmap);
        drawable.setFilterBitmap(false);  // crisp module edges, never blurred
        drawable.setAntiAlias(false);
        preview.setImageDrawable(drawable);
        previewHolder.setVisibility(View.VISIBLE);
        previewNote.setVisibility(View.GONE);

        previewFacts.setText("Version " + code.version + ", " + code.size + " by "
                + code.size + " modules, " + modeName(code.mode) + " mode, "
                + percent(ecc) + " recoverable.");
        payloadLine.setText(payload);
        payloadLine.setVisibility(View.VISIBLE);
        d.setEnabled(saveButton, true);
        d.setEnabled(shareButton, true);
    }

    private void showNoCode(String note) {
        code = null;
        preview.setImageDrawable(null);
        previewHolder.setVisibility(View.GONE);
        previewNote.setText(note);
        previewNote.setVisibility(View.VISIBLE);
        previewFacts.setText("");
        payloadLine.setText("");
        payloadLine.setVisibility(View.GONE);
        d.setEnabled(saveButton, false);
        d.setEnabled(shareButton, false);
    }

    /** What is still needed, said once, so the empty preview is not a dead end. */
    private String firstMissing(Map<String, String> values) {
        for (Payload.Field field : Payload.fields(kind)) {
            String problem = Payload.problem(kind, field, values);
            if (problem != null) {
                return problem;
            }
        }
        return "Fill in the form and the code appears here.";
    }

    private static String percent(QrCode.Ecc level) {
        for (int i = 0; i < LEVELS.length; i++) {
            if (LEVELS[i] == level) {
                return LEVEL_LABELS[i];
            }
        }
        return "";
    }

    private static String modeName(QrCode.Mode mode) {
        switch (mode) {
            case NUMERIC:
                return "numeric";
            case ALPHANUMERIC:
                return "alphanumeric";
            default:
                return "byte";
        }
    }

    // --- saving and sharing ---------------------------------------------------

    /** Writes the code as a PNG inside the app, big enough to print. */
    private File writePng() {
        if (code == null) {
            return null;
        }
        try {
            Bitmap bitmap = QrImage.bitmap(code, QrImage.scaleFor(code, SAVED_WIDTH));
            String name = "qr-" + kind.name().toLowerCase(Locale.US) + "-"
                    + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date())
                    + ".png";
            return QrImage.writePng(bitmap, FilesProvider.dir(this), name);
        } catch (IOException | IllegalStateException e) {
            Log.e(TAG, "could not write the PNG", e);
            toast("Could not write the image: " + e.getMessage());
            return null;
        }
    }

    private void save() {
        File png = writePng();
        if (png == null) {
            return;
        }
        pendingSave = png;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/png");
        intent.putExtra(Intent.EXTRA_TITLE, png.getName());
        start(intent, REQUEST_SAVE, "No file manager here to save with. Use Share instead.");
    }

    private void share() {
        File png = writePng();
        if (png == null) {
            return;
        }
        Uri uri = FilesProvider.uriFor(png);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("image/png");
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.putExtra(Intent.EXTRA_SUBJECT, png.getName());
        intent.setClipData(ClipData.newRawUri(png.getName(), uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        start(Intent.createChooser(intent, "Share the QR code"), -1,
                "Nothing here can share an image.");
    }

    private void start(Intent intent, int request, String whenMissing) {
        try {
            if (request < 0) {
                startActivity(intent);
            } else {
                startActivityForResult(intent, request);
            }
        } catch (ActivityNotFoundException e) {
            toast(whenMissing);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQUEST_SAVE || result != RESULT_OK || data == null
                || data.getData() == null || pendingSave == null) {
            return;
        }
        copy(pendingSave, data.getData());
    }

    private void copy(File from, Uri to) {
        try {
            InputStream in = new FileInputStream(from);
            try {
                OutputStream out = getContentResolver().openOutputStream(to);
                if (out == null) {
                    throw new IOException("cannot write to " + to);
                }
                try {
                    byte[] buffer = new byte[16 * 1024];
                    for (int read; (read = in.read(buffer)) > 0; ) {
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
            toast("Saved " + from.getName());
        } catch (IOException e) {
            Log.e(TAG, "save failed", e);
            toast("Could not save it there: " + e.getMessage());
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    // --- keeping what was typed -----------------------------------------------

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("kind", kind.ordinal());
        state.putInt("ecc", ecc.ordinal());
        for (Map.Entry<Payload.Kind, Map<String, String>> byKind : entries.entrySet()) {
            for (Map.Entry<String, String> field : byKind.getValue().entrySet()) {
                state.putString(byKind.getKey().name() + "/" + field.getKey(),
                        field.getValue());
            }
        }
    }

    private void restore(Bundle state) {
        if (state == null) {
            return;
        }
        kind = Payload.Kind.values()[state.getInt("kind", 0)];
        ecc = QrCode.Ecc.values()[state.getInt("ecc", QrCode.Ecc.MEDIUM.ordinal())];
        for (Map.Entry<Payload.Kind, Map<String, String>> byKind : entries.entrySet()) {
            for (String key : byKind.getValue().keySet()) {
                String saved = state.getString(byKind.getKey().name() + "/" + key);
                if (saved != null) {
                    byKind.getValue().put(key, saved);
                }
            }
        }
    }
}
