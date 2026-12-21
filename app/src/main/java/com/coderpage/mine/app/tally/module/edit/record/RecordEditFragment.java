package com.coderpage.mine.app.tally.module.edit.record;

import android.arch.lifecycle.ViewModelProviders;
import android.content.Context;
import android.content.SharedPreferences;
import android.databinding.DataBindingUtil;
import android.os.Bundle;
import android.support.annotation.Nullable;
import android.support.v4.app.Fragment;
import android.support.v7.app.AlertDialog;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.coderpage.mine.R;
import com.coderpage.mine.app.tally.common.RecordType;
import com.coderpage.mine.app.tally.module.edit.model.Category;
import com.coderpage.mine.tall.module.edit.EditFragmentBinding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * @author lc. 2018-08-29 19:30
 * @since 0.6.0
 *
 * 支出页面
 */

public class RecordEditFragment extends Fragment {

    static final String EXTRA_RECORD_ID = "extra_record_id";
    static final String EXTRA_RECORD_TYPE = "extra_record_type";

    private RecordType mRecordType;
    private RecordViewModel mViewModel;
    private EditFragmentBinding mBinding;
    private RecordCategoryPageAdapter mCategoryPageAdapter;

    public static RecordEditFragment instance(long recordId, RecordType type) {
        Bundle args = new Bundle(1);
        args.putLong(EXTRA_RECORD_ID, recordId);
        args.putSerializable(EXTRA_RECORD_TYPE, type);

        RecordEditFragment fragment = new RecordEditFragment();
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        mViewModel = ViewModelProviders.of(this).get(RecordViewModel.class);
        mBinding = DataBindingUtil.inflate(inflater, R.layout.tally_module_edit_fragment, container, false);
        getLifecycle().addObserver(mViewModel);

        mRecordType = (RecordType) getArguments().getSerializable(EXTRA_RECORD_TYPE);
        initView();
        subscribeUi();
        return mBinding.getRoot();
    }

    private void initView() {
        mCategoryPageAdapter = new RecordCategoryPageAdapter(getActivity(), mViewModel);
        mBinding.categoryViewpager.setAdapter(mCategoryPageAdapter);
        mBinding.focusView.setupWithViewPager(mBinding.categoryViewpager);
        adjustKeyboardHeightByScreen();
        // UIUtils.disableShowSoftInput(mBinding.etAmount);
    }

    /**
     * 按屏幕高度自适应调整键盘单行高度：
     * - 大屏/长屏手机（如 20:9）4 行键盘约占屏幕 36%（单行约 78~88dp），手感更舒适
     * - 小屏 16:9 手机（如 MI 6）保底 60dp，避免遮挡上方分类文字
     */
    private void adjustKeyboardHeightByScreen() {
        if (getResources() == null || mBinding == null) {
            return;
        }
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int minRowHeightPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 60f, dm);
        int maxRowHeightPx = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 92f, dm);
        int targetRowHeightPx = Math.round(dm.heightPixels * 0.36f / 4f);
        int finalRowHeightPx = Math.max(minRowHeightPx, Math.min(maxRowHeightPx, targetRowHeightPx));

        View[] keyViews = new View[]{
                mBinding.tvNum1, mBinding.tvNum2, mBinding.tvNum3, mBinding.ivDelete,
                mBinding.tvNum4, mBinding.tvNum5, mBinding.tvNum6,
                mBinding.tvNum7, mBinding.tvNum8, mBinding.tvNum9,
                mBinding.tvClear, mBinding.tvNum0, mBinding.tvDot
        };
        for (View keyView : keyViews) {
            if (keyView != null && keyView.getLayoutParams() != null) {
                ViewGroup.LayoutParams lp = keyView.getLayoutParams();
                lp.height = finalRowHeightPx;
                keyView.setLayoutParams(lp);
            }
        }
    }

    private void subscribeUi() {
        mBinding.setType(mRecordType);
        mBinding.setActivity(getActivity());
        mBinding.setVm(mViewModel);
        mViewModel.getCategoryList().observe(this, categoryList -> {
            mCategoryPageAdapter.setCategoryList(categoryList);
        });
        mViewModel.getCurrentSelectCategory().observe(this, category -> {
            mBinding.setCategory(category);
            if (category != null && category.getInternal() != null) {
                refreshTags(category.getInternal().getName());
            }
        });
        mViewModel.getActivityRelayTask().observe(this, task -> {
            if (task != null) {
                task.execute(getActivity());
            }
        });
    }

    private void refreshTags(String categoryName) {
        if (mBinding.lyTags == null) return;
        mBinding.lyTags.removeAllViews();
        List<String> tags = loadTags(categoryName);
        for (String tag : tags) {
            TextView tv = new TextView(getContext());
            tv.setText(tag);
            tv.setBackgroundResource(R.drawable.bg_accent_btn_round_stroke);
            tv.setTextColor(getResources().getColor(R.color.colorAccent));
            tv.setPadding(30, 10, 30, 10);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 20, 0);
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> {
                String current = mViewModel.getDesc().get();
                current = current == null ? "" : current;
                mViewModel.getDesc().set(current + tag);
            });
            tv.setOnLongClickListener(v -> {
                new AlertDialog.Builder(getContext())
                        .setMessage("确定删除标签[" + tag + "]吗？")
                        .setPositiveButton("删除", (dialog, which) -> {
                            tags.remove(tag);
                            saveTags(categoryName, tags);
                            refreshTags(categoryName);
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            });
            mBinding.lyTags.addView(tv);
        }

        // Add "+" button
        TextView addBtn = new TextView(getContext());
        addBtn.setText("+");
        addBtn.setBackgroundResource(R.drawable.bg_accent_btn_round_stroke);
        addBtn.setTextColor(getResources().getColor(R.color.colorAccent));
        addBtn.setPadding(30, 10, 30, 10);
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        LinearLayout.LayoutParams lpAdd = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        addBtn.setLayoutParams(lpAdd);
        addBtn.setOnClickListener(v -> {
            EditText input = new EditText(getContext());
            new AlertDialog.Builder(getContext())
                    .setTitle("添加标签")
                    .setView(input)
                    .setPositiveButton("确定", (dialog, which) -> {
                        String newTag = input.getText().toString().trim();
                        if (!TextUtils.isEmpty(newTag)) {
                            tags.add(newTag);
                            saveTags(categoryName, tags);
                            refreshTags(categoryName);
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        });
        mBinding.lyTags.addView(addBtn);
    }

    private List<String> loadTags(String categoryName) {
        SharedPreferences sp = getContext().getSharedPreferences("tally_tags", Context.MODE_PRIVATE);
        String saved = sp.getString(categoryName, null);
        if (saved != null) {
            if (saved.isEmpty()) return new ArrayList<>();
            return new ArrayList<>(Arrays.asList(saved.split(",")));
        }
        // Defaults
        List<String> tags = new ArrayList<>();
        if ("餐饮".equals(categoryName)) {
            tags.add("聚餐");
        } else if ("交通".equals(categoryName)) {
            tags.add("摩托车油费");
            tags.add("汽车油费");
            tags.add("停车费");
            tags.add("地铁卡");
        } else if ("日用品".equals(categoryName)) {
            tags.add("党费");
        }
        return tags;
    }

    private void saveTags(String categoryName, List<String> tags) {
        SharedPreferences sp = getContext().getSharedPreferences("tally_tags", Context.MODE_PRIVATE);
        sp.edit().putString(categoryName, TextUtils.join(",", tags)).apply();
    }
}
