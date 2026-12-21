package com.coderpage.mine.app.tally.ui.widget;

import android.app.DatePickerDialog;
import android.content.Context;
import android.support.v7.app.AlertDialog;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.coderpage.mine.R;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * 自定义日期区间选择弹窗（支持起止日期选择及常用区间快捷按钮）
 */
public class DateRangeSelectDialog {

    public interface OnDateRangeSelectedListener {
        void onDateRangeSelected(long startTimeMillis, long endTimeMillis);
    }

    private final Context mContext;
    private final Calendar mStartCal = Calendar.getInstance();
    private final Calendar mEndCal = Calendar.getInstance();
    private final OnDateRangeSelectedListener mListener;
    private final SimpleDateFormat mDateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    public DateRangeSelectDialog(Context context, long initStartMillis, long initEndMillis,
                                 OnDateRangeSelectedListener listener) {
        mContext = context;
        mListener = listener;
        mStartCal.setTimeInMillis(initStartMillis);
        normalizeStartOfDay(mStartCal);
        mEndCal.setTimeInMillis(initEndMillis);
        normalizeEndOfDay(mEndCal);
    }

    public void show() {
        View contentView = LayoutInflater.from(mContext)
                .inflate(R.layout.tally_dialog_date_range_select, null, false);

        TextView tvStartDate = contentView.findViewById(R.id.tvStartDate);
        TextView tvEndDate = contentView.findViewById(R.id.tvEndDate);
        View lyStartDate = contentView.findViewById(R.id.lyStartDate);
        View lyEndDate = contentView.findViewById(R.id.lyEndDate);

        Runnable refreshLabels = () -> {
            tvStartDate.setText(mDateFormat.format(mStartCal.getTime()));
            tvEndDate.setText(mDateFormat.format(mEndCal.getTime()));
        };
        refreshLabels.run();

        lyStartDate.setOnClickListener(v -> {
            new DatePickerDialog(
                    mContext,
                    (view, year, month, dayOfMonth) -> {
                        mStartCal.set(year, month, dayOfMonth);
                        normalizeStartOfDay(mStartCal);
                        refreshLabels.run();
                    },
                    mStartCal.get(Calendar.YEAR),
                    mStartCal.get(Calendar.MONTH),
                    mStartCal.get(Calendar.DAY_OF_MONTH)
            ).show();
        });

        lyEndDate.setOnClickListener(v -> {
            new DatePickerDialog(
                    mContext,
                    (view, year, month, dayOfMonth) -> {
                        mEndCal.set(year, month, dayOfMonth);
                        normalizeEndOfDay(mEndCal);
                        refreshLabels.run();
                    },
                    mEndCal.get(Calendar.YEAR),
                    mEndCal.get(Calendar.MONTH),
                    mEndCal.get(Calendar.DAY_OF_MONTH)
            ).show();
        });

        contentView.findViewById(R.id.tvPreset7Days).setOnClickListener(v -> {
            setRecentDays(7);
            refreshLabels.run();
        });
        contentView.findViewById(R.id.tvPreset30Days).setOnClickListener(v -> {
            setRecentDays(30);
            refreshLabels.run();
        });
        contentView.findViewById(R.id.tvPreset3Months).setOnClickListener(v -> {
            Calendar now = Calendar.getInstance();
            mEndCal.setTimeInMillis(now.getTimeInMillis());
            normalizeEndOfDay(mEndCal);
            mStartCal.setTimeInMillis(now.getTimeInMillis());
            mStartCal.add(Calendar.MONTH, -3);
            mStartCal.add(Calendar.DAY_OF_MONTH, 1);
            normalizeStartOfDay(mStartCal);
            refreshLabels.run();
        });
        contentView.findViewById(R.id.tvPresetThisYear).setOnClickListener(v -> {
            Calendar now = Calendar.getInstance();
            mEndCal.setTimeInMillis(now.getTimeInMillis());
            normalizeEndOfDay(mEndCal);
            mStartCal.set(now.get(Calendar.YEAR), Calendar.JANUARY, 1);
            normalizeStartOfDay(mStartCal);
            refreshLabels.run();
        });

        AlertDialog dialog = new AlertDialog.Builder(mContext)
                .setTitle("选择日期区间")
                .setView(contentView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, null)
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (mStartCal.getTimeInMillis() > mEndCal.getTimeInMillis()) {
                    Toast.makeText(mContext, "开始日期不能晚于结束日期", Toast.LENGTH_SHORT).show();
                    return;
                }
                dialog.dismiss();
                if (mListener != null) {
                    mListener.onDateRangeSelected(mStartCal.getTimeInMillis(), mEndCal.getTimeInMillis());
                }
            });
        });
        dialog.show();
    }

    private void setRecentDays(int days) {
        Calendar now = Calendar.getInstance();
        mEndCal.setTimeInMillis(now.getTimeInMillis());
        normalizeEndOfDay(mEndCal);
        mStartCal.setTimeInMillis(now.getTimeInMillis());
        mStartCal.add(Calendar.DAY_OF_MONTH, -(days - 1));
        normalizeStartOfDay(mStartCal);
    }

    private static void normalizeStartOfDay(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
    }

    private static void normalizeEndOfDay(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
    }
}
