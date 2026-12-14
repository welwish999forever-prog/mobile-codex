package dev.mobilecodex.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.*;
import java.util.*;

final class DigestEditor extends LinearLayout {
    private boolean english() { return AppLanguage.locale(getContext()).getLanguage().equals("en"); }
    private String tr(String zh,String en) { return english() ? en : zh; }

    private final EditText count, defaults;
    private final LinearLayout list;
    private final List<Row> rows = new ArrayList<>();
    private int visibleCount;
    private final int pad;

    DigestEditor(Context context, SharedPreferences prefs, Bundle state) {
        super(context);
        setOrientation(VERTICAL);
        pad = Math.round(12 * getResources().getDisplayMetrics().density);
        label(this,tr("关键字数量（1–500，留空显示全部）", "Keyword count (1–500, blank shows all)"));
        count = field(this,tr("输入数量", "Enter count"),true);
        label(this,tr("默认正文上限（1–70 个字符）", "Default limit per value (1–70 characters)"));
        LinearLayout controls = horizontal(this);
        defaults = field(controls,tr("默认上限", "Default limit"),true);
        Button apply = new Button(context);
        apply.setText(tr("应用到所有", "Apply to all"));
        controls.addView(apply);
        apply.setOnClickListener(v -> {
            int n = defaultLimit();
            if (n > 0) for (int i=0;i<visibleCount;i++) rows.get(i).limit.setText(String.valueOf(n));
        });
        list = new LinearLayout(context);
        list.setOrientation(VERTICAL);
        addView(list);
        defaults.setText(String.valueOf(prefs.getInt("defaultLimit",70)));
        count.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) { resize(); }
        });
        defaults.setOnFocusChangeListener((view,focused) -> {
            if (!focused && defaultLimit()>0) resize();
        });
        if (state != null && state.containsKey("draftRows")) {
            defaults.setText(state.getString("draftDefault"));
            ArrayList<String> draft = state.getStringArrayList("draftRows");
            for (int i=0;i<draft.size();i+=3) addRow(draft.get(i),draft.get(i+1),draft.get(i+2));
            count.setText(state.getString("draftCount"));
        } else {
            Map<String,String> selected = DigestFields.selection(prefs.getString("fields",""));
            int[] limits = DigestFields.limits(prefs.getString("limits",""),selected.size());
            int i=0;
            for (Map.Entry<String,String> entry : selected.entrySet()) {
                String name = entry.getKey();
                addRow(name,name.equals(entry.getValue()) ? "" : entry.getValue(),String.valueOf(limits[i++]));
            }
            count.setText(rows.isEmpty() ? "" : String.valueOf(rows.size()));
        }
    }

    void saveDraft(Bundle state) {
        ArrayList<String> draft = new ArrayList<>();
        for (Row row : rows) Collections.addAll(draft,text(row.name),text(row.alias),text(row.limit));
        state.putStringArrayList("draftRows",draft);
        state.putString("draftCount",text(count));
        state.putString("draftDefault",text(defaults));
    }

    private void label(LinearLayout parent,String title) {
        TextView view = new TextView(getContext());
        view.setText(title);
        view.setPadding(0,pad,0,0);
        parent.addView(view);
    }

    private LinearLayout horizontal(LinearLayout parent) {
        LinearLayout line = new LinearLayout(getContext());
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        parent.addView(line);
        return line;
    }

    private EditText field(LinearLayout parent,String hint,boolean numeric) {
        EditText edit = new EditText(getContext());
        edit.setHint(hint);
        edit.setContentDescription(hint);
        edit.setSingleLine();
        edit.setTextSize(16);
        if (numeric) edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (parent.getOrientation()==HORIZONTAL) parent.addView(edit,new LayoutParams(0,-2,1));
        else parent.addView(edit);
        return edit;
    }

    private final class Row {
        final LinearLayout group = new LinearLayout(getContext());
        final EditText name, alias, limit;
        Row(int number) {
            group.setOrientation(VERTICAL);
            group.setPadding(pad,0,pad,pad);
            group.setBackgroundColor(0xfff2f6f5);
            LayoutParams params = new LayoutParams(-1,-2);
            params.topMargin=pad;
            list.addView(group,params);
            label(group,tr("关键字 ", "Keyword ") + number);
            LinearLayout names = horizontal(group);
            name = field(names,tr("关键字", "Keyword"),false);
            alias = field(names,tr("显示别名（可选）", "Alias (optional)"),false);
            LinearLayout line = horizontal(group);
            label(line,tr("正文最多字符  ", "Max characters  "));
            limit = field(line,"1–70",true);
        }
    }

    private void addRow(String name,String alias,String limit) {
        Row row = new Row(rows.size()+1);
        rows.add(row);
        row.name.setText(name);
        row.alias.setText(alias);
        row.limit.setText(limit);
    }

    private static String text(EditText edit) { return edit.getText().toString().trim(); }

    private int number(EditText edit,int max) {
        try {
            int value = Integer.parseInt(text(edit));
            if (value >= 1 && value <= max) return value;
        } catch (NumberFormatException ignored) {}
        edit.setError(tr("请输入 1 至 ", "Enter a number from 1 to ") + max);
        return 0;
    }

    int defaultLimit() { return number(defaults,70); }

    private void resize() {
        int n = text(count).isEmpty() ? 0 : number(count,Math.max(500,rows.size()));
        if (n == 0 && !text(count).isEmpty()) return;
        if (n > rows.size() && defaultLimit()==0) return;
        while (rows.size()<n) addRow("","",text(defaults));
        visibleCount=n;
        for (int i=0;i<rows.size();i++) rows.get(i).group.setVisibility(i<n ? VISIBLE : GONE);
    }

    String removed() {
        List<String> removed = new ArrayList<>();
        for (int i=visibleCount;i<rows.size();i++) {
            String name=text(rows.get(i).name);
            if (!name.isEmpty()) removed.add(name);
        }
        return String.join(", ",removed);
    }

    void importRows(Map<String,String> selected) {
        if (defaultLimit()==0) return;
        Map<String,String> oldLimits=new HashMap<>();
        for (Row row:rows) oldLimits.put(text(row.name),text(row.limit));
        list.removeAllViews();
        rows.clear();
        selected.forEach((name,alias) -> addRow(name,name.equals(alias) ? "" : alias,oldLimits.getOrDefault(name,text(defaults))));
        count.setText(String.valueOf(rows.size()));
    }

    String spec(boolean importing) {
        resize();
        if (defaultLimit()==0 || (!text(count).isEmpty() && number(count,Math.max(500,rows.size()))==0))
            throw new IllegalArgumentException(tr("请检查数量和默认上限", "Check the count and default limit"));
        List<String> lines=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for (int i=0;i<visibleCount;i++) {
            Row row=rows.get(i);
            String key=text(row.name), alias=text(row.alias);
            if (importing && key.isEmpty() && alias.isEmpty()) continue;
            if (key.isEmpty() || key.contains("=") || !seen.add(key)) {
                row.name.setError(tr("请填写唯一的关键字，避开等号", "Use a unique keyword without an equals sign"));
                throw new IllegalArgumentException(tr("请检查关键字 ", "Check keyword ") + (i+1));
            }
            try { DigestFields.selection(key); }
            catch (IllegalArgumentException e) {
                row.name.setError(tr("关键字含有保留符号", "Keyword contains reserved symbols"));
                throw new IllegalArgumentException(tr("请检查关键字 ", "Check keyword ") + (i+1));
            }
            if (number(row.limit,70)==0) throw new IllegalArgumentException(tr("请检查正文上限", "Check the character limit"));
            lines.add(alias.isEmpty() ? key : key+"="+alias);
        }
        return String.join("\n",lines);
    }

    String limits() {
        List<String> result=new ArrayList<>();
        for (int i=0;i<visibleCount;i++) {
            int characters = Integer.parseInt(text(rows.get(i).limit));
            result.add(String.valueOf(characters));
        }
        return String.join(",",result);
    }
}
