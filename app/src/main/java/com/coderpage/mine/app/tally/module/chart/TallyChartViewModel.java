package com.coderpage.mine.app.tally.module.chart;

import android.app.Activity;
import android.app.Application;
import android.arch.lifecycle.Lifecycle;
import android.arch.lifecycle.LifecycleObserver;
import android.arch.lifecycle.LifecycleOwner;
import android.arch.lifecycle.LiveData;
import android.arch.lifecycle.MutableLiveData;
import android.arch.lifecycle.OnLifecycleEvent;
import android.content.Intent;
import android.databinding.ObservableBoolean;
import android.databinding.ObservableField;
import android.util.Pair;

import com.coderpage.base.common.Callback;
import com.coderpage.base.common.IError;
import com.coderpage.base.common.SimpleCallback;
import com.coderpage.base.utils.ArrayUtils;
import com.coderpage.base.utils.LogUtils;
import com.coderpage.base.utils.ResUtils;
import com.coderpage.base.utils.WrappedLong;
import com.coderpage.base.utils.WrappedObject;
import com.coderpage.framework.BaseViewModel;
import com.coderpage.framework.ViewReliedTask;
import com.coderpage.mine.R;
import com.coderpage.mine.app.tally.common.utils.TallyUtils;
import com.coderpage.mine.app.tally.module.chart.data.CategoryData;
import com.coderpage.mine.app.tally.module.chart.data.DailyData;
import com.coderpage.mine.app.tally.module.chart.data.Month;
import com.coderpage.mine.app.tally.module.chart.data.MonthlyData;
import com.coderpage.mine.app.tally.module.chart.data.MonthlyDataList;
import com.coderpage.mine.app.tally.module.chart.data.MonthlyEntryData;
import com.coderpage.mine.app.tally.module.records.RecordQuery;
import com.coderpage.mine.app.tally.module.records.RecordsActivity;
import com.coderpage.mine.app.tally.ui.widget.DateRangeSelectDialog;
import com.coderpage.mine.app.tally.ui.widget.MonthSelectDialog;
import com.coderpage.mine.app.tally.utils.DateUtils;
import com.coderpage.mine.app.tally.utils.TimeUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * @author lc. 2018-09-24 15:34
 * @since 0.6.0
 *
 * 展示 年账单折线图、日支出柱状图、日收入柱状图、支出分类饼图、收入分类饼图
 */

public class TallyChartViewModel extends BaseViewModel implements LifecycleObserver {

    private static final String TAG = LogUtils.makeLogTag(TallyChartViewModel.class);

    /** 图表模式：按月（展示日柱状图） */
    private static final int CHART_MODE_DAILY = 0;
    /** 图表模式：按年（展示月折线图） */
    private static final int CHART_MODE_YEARLY = 1;
    /** 图表模式：自定义日期区间 */
    private static final int CHART_MODE_CUSTOM_RANGE = 2;
    /** 自定义区间超过此天数时自动切换为按月折线图 */
    private static final int CUSTOM_RANGE_DAILY_MAX_DAYS = 62;

    /** 当前图表模式 */
    private int mChartMode = CHART_MODE_DAILY;
    /** 自定义区间开始/结束时间（毫秒） */
    private long mCustomStartMillis = 0L;
    private long mCustomEndMillis = 0L;
    /** 请求版本号，避免快速左右滑动导致旧数据覆盖新数据 */
    private final AtomicInteger mRequestSeq = new AtomicInteger(0);

    /** 账单开始日期 */
    private Calendar mStartDate;
    /** 账单结束日期 */
    private Calendar mEndDate;

    private List<Month> mSelectableMonthList = new ArrayList<>();

    /** 当前时间 */
    private ObservableField<String> mCurrentDateText = new ObservableField<>("");
    /** 支出总额 */
    private ObservableField<String> mExpenseTotalAmountText = new ObservableField<>("");
    /** 收入总额 */
    private ObservableField<String> mIncomeTotalAmountText = new ObservableField<>("");
    /** 是否展示日柱状图（true: 柱状图, false: 月折线图） */
    private ObservableBoolean mDisplayDailyChart = new ObservableBoolean(true);
    /** 是否处于自定义区间模式 */
    private ObservableBoolean mDisplayCustomRange = new ObservableBoolean(false);
    /** 右侧日/年账单切换按钮文案 */
    private ObservableField<String> mSwitchChartModeText = new ObservableField<>("");
    /** 是否显示为支出账单 */
    private ObservableBoolean mDisplayExpenseChart = new ObservableBoolean(true);

    private List<DailyData> mDailyExpenseList = new ArrayList<>();
    private List<DailyData> mDailyIncomeList = new ArrayList<>();
    private List<MonthlyData> mMonthlyExpenseList = new ArrayList<>();
    private List<MonthlyData> mMonthlyIncomeList = new ArrayList<>();
    private List<CategoryData> mCategoryDailyExpenseList = new ArrayList<>();
    private List<CategoryData> mCategoryDailyIncomeList = new ArrayList<>();
    private List<CategoryData> mCategoryYearlyExpenseList = new ArrayList<>();
    private List<CategoryData> mCategoryYearlyIncomeList = new ArrayList<>();

    /** 月单位的收入列表 */
    private MutableLiveData<MonthlyDataList> mObservableMonthlyDataList = new MutableLiveData<>();
    /** 日单位的支出列表 */
    private MutableLiveData<List<DailyData>> mObservableDailyExpenseList = new MutableLiveData<>();
    /** 日单位的收入列表 */
    private MutableLiveData<List<DailyData>> mObservableDailyIncomeList = new MutableLiveData<>();
    /** 消费分类金额列表 */
    private MutableLiveData<List<CategoryData>> mObservableCategoryExpenseDataList = new MutableLiveData<>();
    /** 收入分类金额列表 */
    private MutableLiveData<List<CategoryData>> mObservableCategoryIncomeDataList = new MutableLiveData<>();

    private MutableLiveData<ViewReliedTask<Activity>> mViewReliedTask = new MutableLiveData<>();

    private TallyChartRepository mRepository;

    public TallyChartViewModel(Application application) {
        super(application);
        mRepository = new TallyChartRepository();
        mSwitchChartModeText.set(ResUtils.getString(application, R.string.tally_switch_to_yearly_chart));
    }

    public ObservableField<String> getCurrentDateText() {
        return mCurrentDateText;
    }

    public ObservableBoolean getDisplayDailyChart() {
        return mDisplayDailyChart;
    }

    public ObservableBoolean getDisplayCustomRange() {
        return mDisplayCustomRange;
    }

    public ObservableField<String> getSwitchChartModeText() {
        return mSwitchChartModeText;
    }

    public ObservableField<String> getExpenseTotalAmountText() {
        return mExpenseTotalAmountText;
    }

    public ObservableField<String> getIncomeTotalAmountText() {
        return mIncomeTotalAmountText;
    }

    public ObservableBoolean getDisplayExpenseChart() {
        return mDisplayExpenseChart;
    }

    LiveData<List<DailyData>> getDailyExpenseList() {
        return mObservableDailyExpenseList;
    }

    LiveData<List<DailyData>> getDailyIncomeList() {
        return mObservableDailyIncomeList;
    }

    LiveData<MonthlyDataList> getMonthlyDataList() {
        return mObservableMonthlyDataList;
    }

    LiveData<List<CategoryData>> getCategoryExpenseDataList() {
        return mObservableCategoryExpenseDataList;
    }

    LiveData<List<CategoryData>> getCategoryIncomeDataList() {
        return mObservableCategoryIncomeDataList;
    }

    LiveData<ViewReliedTask<Activity>> getViewReliedTask() {
        return mViewReliedTask;
    }

    /**
     * 选择日期点击
     *
     * @param activity activity
     */
    void onSelectDateClick(Activity activity) {
        Month currentMonth = new Month();
        currentMonth.setYear(mStartDate.get(Calendar.YEAR));
        currentMonth.setMonth(mStartDate.get(Calendar.MONTH) + 1);

        new MonthSelectDialog(activity, mSelectableMonthList, new MonthSelectDialog.DateSelectListener() {
            @Override
            public void onMonthSelect(MonthSelectDialog dialog, Month month) {
                dialog.dismiss();
                Pair<Long, Long> monthDateRange = DateUtils.monthDateRange(month.getYear(), month.getMonth());
                mStartDate.setTimeInMillis(monthDateRange.first);
                mEndDate.setTimeInMillis(monthDateRange.second);

                if (mChartMode == CHART_MODE_CUSTOM_RANGE) {
                    mChartMode = CHART_MODE_DAILY;
                    mDisplayCustomRange.set(false);
                    mDisplayDailyChart.set(true);
                    mSwitchChartModeText.set(ResUtils.getString(getApplication(), R.string.tally_switch_to_yearly_chart));
                }

                clearData();
                refreshData();
            }
        }, currentMonth).show();
    }

    /** 点击自定义日期区间按钮 */
    public void onCustomDateRangeClick(Activity activity) {
        long initStart = mCustomStartMillis > 0 ? mCustomStartMillis : mStartDate.getTimeInMillis();
        long initEnd = mCustomEndMillis > 0 ? mCustomEndMillis : Math.min(mEndDate.getTimeInMillis(), DateUtils.todayEndUnixTime());
        if (initStart > initEnd) {
            initStart = mStartDate.getTimeInMillis();
            initEnd = mEndDate.getTimeInMillis();
        }
        new DateRangeSelectDialog(activity, initStart, initEnd, this::applyCustomDateRange).show();
    }

    /** 点击顶部日期标题：区间模式下重新选择区间，否则弹出月份选择 */
    public void onDateTitleClick(Activity activity) {
        if (mChartMode == CHART_MODE_CUSTOM_RANGE) {
            onCustomDateRangeClick(activity);
        } else {
            onSelectDateClick(activity);
        }
    }

    /** 应用自定义日期区间 */
    private void applyCustomDateRange(long startMillis, long endMillis) {
        mCustomStartMillis = startMillis;
        mCustomEndMillis = endMillis;
        mChartMode = CHART_MODE_CUSTOM_RANGE;
        mDisplayCustomRange.set(true);

        long spanDays = (endMillis - startMillis) / TimeUtils.DAY_MILLSECONDS + 1;
        mDisplayDailyChart.set(spanDays <= CUSTOM_RANGE_DAILY_MAX_DAYS);
        mSwitchChartModeText.set(ResUtils.getString(getApplication(), R.string.tally_switch_to_daily_chart));

        clearData();
        refreshData();
    }

    /** 切换到上一个周期（月账单：上一个月；年账单：上一年） */
    public boolean switchToPreviousPeriod() {
        return shiftPeriod(-1);
    }

    /** 切换到下一个周期（月账单：下一个月；年账单：下一年） */
    public boolean switchToNextPeriod() {
        return shiftPeriod(1);
    }

    private boolean shiftPeriod(int delta) {
        if (mChartMode == CHART_MODE_CUSTOM_RANGE) {
            return false;
        }
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(mStartDate.getTimeInMillis());
        if (mChartMode == CHART_MODE_YEARLY) {
            target.add(Calendar.YEAR, delta);
        } else {
            target.add(Calendar.MONTH, delta);
        }
        int targetYear = target.get(Calendar.YEAR);
        int targetMonth = target.get(Calendar.MONTH) + 1;
        Pair<Long, Long> monthDateRange = DateUtils.monthDateRange(targetYear, targetMonth);
        mStartDate.setTimeInMillis(monthDateRange.first);
        mEndDate.setTimeInMillis(monthDateRange.second);

        clearData();
        refreshData();
        return true;
    }

    /** 月账单 每日数据 点击 */
    void onDailyMarkerViewClick(Activity activity, DailyData dailyData) {
        Pair<Long, Long> dayTimeRange = DateUtils.dayDateRange(
                dailyData.getYear(), dailyData.getMonth(), dailyData.getDayOfMonth());
        RecordQuery query = new RecordQuery.Builder()
                .setType(mDisplayExpenseChart.get() ? RecordQuery.TYPE_EXPENSE : RecordQuery.TYPE_INCOME)
                .setStartTime(dayTimeRange.first)
                .setEndTime(dayTimeRange.second)
                .build();
        RecordsActivity.open(activity, query);
    }

    /** 年账单 每月数据 点击 */
    void onMonthlyMarkerViewClick(Activity activity, MonthlyEntryData monthlyData) {
        Pair<Long, Long> dayTimeRange = DateUtils.monthDateRange(
                monthlyData.getMonth().getYear(), monthlyData.getMonth().getMonth());
        long startTime = dayTimeRange.first;
        long endTime = dayTimeRange.second;
        if (mChartMode == CHART_MODE_CUSTOM_RANGE) {
            startTime = Math.max(startTime, mCustomStartMillis);
            endTime = Math.min(endTime, mCustomEndMillis);
        }
        RecordQuery query = new RecordQuery.Builder()
                .setType(mDisplayExpenseChart.get() ? RecordQuery.TYPE_EXPENSE : RecordQuery.TYPE_INCOME)
                .setStartTime(startTime)
                .setEndTime(endTime)
                .build();
        RecordsActivity.open(activity, query);
    }

    /** 格式化分类数据金额 */
    public String formatCategoryDataAmount(CategoryData data) {
        return "¥" + TallyUtils.formatDisplayMoney(data.getAmount());
    }

    /** 显示为 支出账单 点击 */
    public void onSelectAsExpenseChartClick() {
        mDisplayExpenseChart.set(true);
        refreshData();
    }

    /** 显示为 收入账单 点击 */
    public void onSelectAsIncomeChartClick() {
        mDisplayExpenseChart.set(false);
        refreshData();
    }

    /** 切换 日账单、年账单点击 */
    public void onSwitchChartModelClick() {
        if (mChartMode == CHART_MODE_DAILY) {
            // 当前显示为 日账单，切换为年账单
            onSelectAsYearChartClick();
        } else {
            // 当前显示为 年账单 或 自定义区间，切换回日账单
            onSelectAsDailyChartClick();
        }
    }

    /** 分类数据 ITEM 点击 */
    public void onCategoryDataItemClick(CategoryData categoryData) {
        mViewReliedTask.setValue(activity -> {
            RecordsActivity.open(activity, new RecordQuery.Builder()
                    .setStartTime(categoryData.getStartDate())
                    .setEndTime(categoryData.getEndDate())
                    .setType(categoryData.getType())
                    .setCategoryUniqueNameArray(new String[]{categoryData.getCategoryUniqueName()})
                    .build());
        });
    }

    /** 显示为 年账单 点击 */
    private void onSelectAsYearChartClick() {
        boolean fromCustom = mChartMode == CHART_MODE_CUSTOM_RANGE;
        mChartMode = CHART_MODE_YEARLY;
        mDisplayCustomRange.set(false);
        mDisplayDailyChart.set(false);
        mSwitchChartModeText.set(ResUtils.getString(getApplication(), R.string.tally_switch_to_daily_chart));
        if (fromCustom) {
            clearData();
        }
        refreshData();
    }

    /** 显示为 日账单 点击 */
    private void onSelectAsDailyChartClick() {
        boolean fromCustom = mChartMode == CHART_MODE_CUSTOM_RANGE;
        mChartMode = CHART_MODE_DAILY;
        mDisplayCustomRange.set(false);
        mDisplayDailyChart.set(true);
        mSwitchChartModeText.set(ResUtils.getString(getApplication(), R.string.tally_switch_to_yearly_chart));
        if (fromCustom) {
            clearData();
        }
        refreshData();
    }

    private void init() {
        mRepository.queryFirstRecordTime(new Callback<Long, IError>() {
            @Override
            public void success(Long firstRecordTime) {
                Month firstMonth = new Month();
                Month currentMonth = new Month();

                Calendar calendar = Calendar.getInstance();
                currentMonth.setYear(calendar.get(Calendar.YEAR));
                currentMonth.setMonth(calendar.get(Calendar.MONTH) + 1);

                calendar.setTimeInMillis(firstRecordTime);
                firstMonth.setYear(calendar.get(Calendar.YEAR));
                firstMonth.setMonth(calendar.get(Calendar.MONTH) + 1);

                for (int y = firstMonth.getYear(); y <= currentMonth.getYear(); y++) {

                    for (int m = 1; m <= 12; m++) {
                        Month month = new Month();
                        month.setYear(y);
                        month.setMonth(m);
                        mSelectableMonthList.add(month);

                        if (y == currentMonth.getYear() && m == currentMonth.getMonth()) {
                            break;
                        }
                    }
                }
            }

            @Override
            public void failure(IError iError) {
                LogUtils.LOGE(TAG, "query first record time error:" + iError.toString());
            }
        });
    }

    private void clearData() {
        mDailyExpenseList.clear();
        mDailyIncomeList.clear();
        mMonthlyExpenseList.clear();
        mMonthlyIncomeList.clear();
        mCategoryDailyExpenseList.clear();
        mCategoryDailyIncomeList.clear();
        mCategoryYearlyExpenseList.clear();
        mCategoryYearlyIncomeList.clear();

        mObservableMonthlyDataList.setValue(null);
        mObservableDailyExpenseList.setValue(null);
        mObservableDailyIncomeList.setValue(null);
        mObservableCategoryExpenseDataList.setValue(null);
        mObservableCategoryIncomeDataList.setValue(null);
    }

    private void refreshData() {
        final int requestSeq = mRequestSeq.incrementAndGet();
        boolean isDisplayAsDaily = mDisplayDailyChart.get();
        boolean isDisplayExpense = mDisplayExpenseChart.get();

        if (isDisplayAsDaily) {
            // 查询日账单数据（月模式或 <=62 天的自定义区间模式）
            queryDailyData(v -> {
                if (requestSeq != mRequestSeq.get()) {
                    return;
                }
                // 显示日账单图标
                boolean hasExpense = ArrayUtils.contains(mDailyExpenseList, item -> item.getAmount() > 0);
                boolean hasIncome = ArrayUtils.contains(mDailyIncomeList, item -> item.getAmount() > 0);
                // 没有消费记录，清除集合
                if (!hasExpense) {
                    mDailyExpenseList.clear();
                }
                // 没有收入记录，清除集合
                if (!hasIncome) {
                    mDailyIncomeList.clear();
                }
                if (isDisplayExpense) {
                    mObservableDailyExpenseList.postValue(new ArrayList<>(mDailyExpenseList));
                    mObservableCategoryExpenseDataList.postValue(new ArrayList<>(mCategoryDailyExpenseList));
                } else {
                    mObservableDailyIncomeList.postValue(new ArrayList<>(mDailyIncomeList));
                    mObservableCategoryIncomeDataList.postValue(new ArrayList<>(mCategoryDailyIncomeList));
                }

                // 显示账单金额
                displayDailyExpenseAmountTotal();
                displayDailyIncomeAmountTotal();
            });
        } else {
            queryYearlyData(v -> {
                if (requestSeq != mRequestSeq.get()) {
                    return;
                }
                // 年账单或 >62 天的自定义区间：支出、收入 折线图
                boolean hasExpense = ArrayUtils.contains(mMonthlyExpenseList, item -> item.getAmount() > 0);
                boolean hasIncome = ArrayUtils.contains(mMonthlyIncomeList, item -> item.getAmount() > 0);
                // 没有支出记录也没有收入记录，不显示图标
                if (!hasExpense && !hasIncome) {
                    mMonthlyExpenseList.clear();
                    mMonthlyIncomeList.clear();
                }

                MonthlyDataList monthlyDataList = new MonthlyDataList();
                monthlyDataList.setExpenseList(new ArrayList<>(mMonthlyExpenseList));
                monthlyDataList.setIncomeList(new ArrayList<>(mMonthlyIncomeList));
                mObservableMonthlyDataList.postValue(monthlyDataList);

                // 年账单/跨月区间 分类饼图
                if (isDisplayExpense) {
                    mObservableCategoryExpenseDataList.postValue(new ArrayList<>(mCategoryYearlyExpenseList));
                } else {
                    mObservableCategoryIncomeDataList.postValue(new ArrayList<>(mCategoryYearlyIncomeList));
                }

                displayMonthlyExpenseAmountTotal();
                displayMonthlyIncomeAmountTotal();
            });
        }
    }

    /***
     * 查询日账单数据
     * @param callback 回调
     */
    private void queryDailyData(SimpleCallback<Void> callback) {

        long startTime = mChartMode == CHART_MODE_CUSTOM_RANGE ? mCustomStartMillis : mStartDate.getTimeInMillis();
        long endTime = mChartMode == CHART_MODE_CUSTOM_RANGE ? mCustomEndMillis : mEndDate.getTimeInMillis();

        int queryModuleCount = 4;
        AtomicInteger queryCount = new AtomicInteger(0);

        // 读取日支出数据
        if (!mDailyExpenseList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryDailyExpense(startTime, endTime, new Callback<List<DailyData>, IError>() {
                @Override
                public void success(List<DailyData> dailyDataList) {
                    dailyDataList = completeEmptyDailyData(startTime, endTime, dailyDataList);
                    mDailyExpenseList.clear();
                    mDailyExpenseList.addAll(dailyDataList);

                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    mDailyExpenseList.clear();
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }

        // 查询日收入数据
        if (!mDailyIncomeList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryDailyInCome(startTime, endTime, new Callback<List<DailyData>, IError>() {
                @Override
                public void success(List<DailyData> dailyDataList) {
                    dailyDataList = completeEmptyDailyData(startTime, endTime, dailyDataList);
                    mDailyIncomeList.clear();
                    mDailyIncomeList.addAll(dailyDataList);
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    mDailyIncomeList.clear();
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }

        // 查询日账单支出分类数据
        if (!mCategoryDailyExpenseList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryCategoryExpense(startTime, endTime, new Callback<List<CategoryData>, IError>() {
                @Override
                public void success(List<CategoryData> categoryData) {
                    mCategoryDailyExpenseList.clear();
                    if (categoryData != null) {
                        mCategoryDailyExpenseList.addAll(categoryData);
                    }
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    mCategoryDailyExpenseList.clear();
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }

        // 查询日账单收入分类数据
        if (!mCategoryDailyIncomeList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryCategoryIncome(startTime, endTime, new Callback<List<CategoryData>, IError>() {
                @Override
                public void success(List<CategoryData> categoryData) {
                    mCategoryDailyIncomeList.clear();
                    if (categoryData != null) {
                        mCategoryDailyIncomeList.addAll(categoryData);
                    }
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    mCategoryDailyIncomeList.clear();
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }
    }

    /** 查询年账单或跨月自定义区间数据 */
    private void queryYearlyData(SimpleCallback<Void> callback) {
        long startTime;
        long endTime;
        if (mChartMode == CHART_MODE_CUSTOM_RANGE) {
            startTime = mCustomStartMillis;
            endTime = mCustomEndMillis;
        } else {
            Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(mStartDate.getTimeInMillis() + (mEndDate.getTimeInMillis() - mStartDate.getTimeInMillis()) / 2);
            Pair<Long, Long> yearDateRange = DateUtils.yearDateRange(calendar.get(Calendar.YEAR));
            startTime = yearDateRange.first;
            endTime = yearDateRange.second;
        }

        int queryModuleCount = 4;
        AtomicInteger queryCount = new AtomicInteger(0);

        // 查询支出年账单
        if (!mMonthlyExpenseList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryMonthlyExpense(startTime, endTime, new Callback<List<MonthlyData>, IError>() {
                @Override
                public void success(List<MonthlyData> list) {
                    // 补全空数据
                    list = completeEmptyMonthlyData(startTime, endTime, list);
                    mMonthlyExpenseList.clear();
                    mMonthlyExpenseList.addAll(list);
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }

        // 查询收入年账单数据
        if (!mMonthlyIncomeList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryMonthlyIncome(startTime, endTime, new Callback<List<MonthlyData>, IError>() {
                @Override
                public void success(List<MonthlyData> list) {
                    // 补全空数据
                    list = completeEmptyMonthlyData(startTime, endTime, list);
                    mMonthlyIncomeList.clear();
                    mMonthlyIncomeList.addAll(list);
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }

        // 查询年账单支出分类数据
        if (!mCategoryYearlyExpenseList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryCategoryExpense(startTime, endTime, new Callback<List<CategoryData>, IError>() {
                @Override
                public void success(List<CategoryData> categoryData) {
                    mCategoryYearlyExpenseList.clear();
                    if (categoryData != null) {
                        mCategoryYearlyExpenseList.addAll(categoryData);
                    }
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    mCategoryYearlyExpenseList.clear();
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }

        // 查询年账单收入分类数据
        if (!mCategoryYearlyIncomeList.isEmpty()) {
            if (queryCount.incrementAndGet() == queryModuleCount) {
                callback.success(null);
            }
        } else {
            mRepository.queryCategoryIncome(startTime, endTime, new Callback<List<CategoryData>, IError>() {
                @Override
                public void success(List<CategoryData> categoryData) {
                    mCategoryYearlyIncomeList.clear();
                    if (categoryData != null) {
                        mCategoryYearlyIncomeList.addAll(categoryData);
                    }
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }

                @Override
                public void failure(IError iError) {
                    mCategoryYearlyIncomeList.clear();
                    if (queryCount.incrementAndGet() == queryModuleCount) {
                        callback.success(null);
                    }
                }
            });
        }
    }

    /** 格式化顶部日期标题 */
    private String formatCurrentDateTitle(boolean isYearly) {
        if (mChartMode == CHART_MODE_CUSTOM_RANGE) {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            String startStr = sdf.format(new Date(mCustomStartMillis));
            String endStr = sdf.format(new Date(mCustomEndMillis));
            if (startStr.equals(endStr)) {
                return startStr + " 账单";
            }
            return startStr + " ~ " + endStr + " 账单";
        }
        int year = mStartDate.get(Calendar.YEAR);
        if (isYearly) {
            return ResUtils.getString(getApplication(), R.string.tally_bill_of_year_format, year);
        }
        int month = mStartDate.get(Calendar.MONTH) + 1;
        return ResUtils.getString(getApplication(), R.string.tally_bill_of_month_format, year, month);
    }

    /** 显示日账单支出总额 */
    private void displayDailyExpenseAmountTotal() {
        final WrappedLong recordCount = new WrappedLong(0);
        final WrappedObject<Double> total = new WrappedObject<>(0D);
        ArrayUtils.forEach(mDailyExpenseList, (count, index, item) -> {
            total.set(total.get() + item.getAmount());
            recordCount.set(recordCount.get() + item.getCount());
        });

        String money = "¥" + TallyUtils.formatDisplayMoney(total.get());
        mCurrentDateText.set(formatCurrentDateTitle(false));
        mExpenseTotalAmountText.set(ResUtils.getString(getApplication(), R.string.tally_expense_data_format, recordCount.get(), money));
    }

    /** 显示日账单收入总额 */
    private void displayDailyIncomeAmountTotal() {
        final WrappedLong recordCount = new WrappedLong(0);
        final WrappedObject<Double> total = new WrappedObject<>(0D);
        ArrayUtils.forEach(mDailyIncomeList, (count, index, item) -> {
            total.set(total.get() + item.getAmount());
            recordCount.set(recordCount.get() + item.getCount());
        });

        String money = "¥" + TallyUtils.formatDisplayMoney(total.get());
        mCurrentDateText.set(formatCurrentDateTitle(false));
        mIncomeTotalAmountText.set(ResUtils.getString(getApplication(), R.string.tally_income_data_format, recordCount.get(), money));
    }

    /** 显示月账单支出总额 */
    private void displayMonthlyExpenseAmountTotal() {
        final WrappedLong recordCount = new WrappedLong(0);
        final WrappedObject<Double> total = new WrappedObject<>(0D);
        ArrayUtils.forEach(mMonthlyExpenseList, (count, index, item) -> {
            total.set(total.get() + item.getAmount());
            recordCount.set(recordCount.get() + item.getCount());
        });

        String money = "¥" + TallyUtils.formatDisplayMoney(total.get());
        mCurrentDateText.set(formatCurrentDateTitle(true));
        mExpenseTotalAmountText.set(ResUtils.getString(getApplication(), R.string.tally_expense_data_format, recordCount.get(), money));
    }

    /** 显示月账单收入总额 */
    private void displayMonthlyIncomeAmountTotal() {
        final WrappedLong recordCount = new WrappedLong(0);
        final WrappedObject<Double> total = new WrappedObject<>(0D);
        ArrayUtils.forEach(mMonthlyIncomeList, (count, index, item) -> {
            total.set(total.get() + item.getAmount());
            recordCount.set(recordCount.get() + item.getCount());
        });

        String money = "¥" + TallyUtils.formatDisplayMoney(total.get());
        mCurrentDateText.set(formatCurrentDateTitle(true));
        mIncomeTotalAmountText.set(ResUtils.getString(getApplication(), R.string.tally_income_data_format, recordCount.get(), money));
    }

    /**
     * 补全起止日期内日记录数据，若有自然日没有记录，以空数据补全
     *
     * @param startDate     开始日期
     * @param endDate       结束日期
     * @param dailyDataList 源数据。
     * @return 补全后的数据集合
     */
    private List<DailyData> completeEmptyDailyData(long startDate, long endDate, List<DailyData> dailyDataList) {
        Map<String, DailyData> existingMap = new HashMap<>();
        if (dailyDataList != null) {
            for (DailyData item : dailyDataList) {
                String key = item.getYear() + "-" + item.getMonth() + "-" + item.getDayOfMonth();
                existingMap.put(key, item);
            }
        }

        Calendar cursorCal = Calendar.getInstance();
        cursorCal.setTimeInMillis(startDate);
        cursorCal.set(Calendar.HOUR_OF_DAY, 0);
        cursorCal.set(Calendar.MINUTE, 0);
        cursorCal.set(Calendar.SECOND, 0);
        cursorCal.set(Calendar.MILLISECOND, 0);

        Calendar endCal = Calendar.getInstance();
        endCal.setTimeInMillis(endDate);
        endCal.set(Calendar.HOUR_OF_DAY, 0);
        endCal.set(Calendar.MINUTE, 0);
        endCal.set(Calendar.SECOND, 0);
        endCal.set(Calendar.MILLISECOND, 0);

        int totalDayCount = Math.max(1, (int) ((endDate - startDate) / TimeUtils.DAY_MILLSECONDS + 2));
        List<DailyData> result = new ArrayList<>(totalDayCount);

        while (!cursorCal.after(endCal)) {
            int year = cursorCal.get(Calendar.YEAR);
            int month = cursorCal.get(Calendar.MONTH) + 1;
            int day = cursorCal.get(Calendar.DAY_OF_MONTH);
            String key = year + "-" + month + "-" + day;

            DailyData existing = existingMap.get(key);
            if (existing != null) {
                result.add(existing);
            } else {
                DailyData dailyData = new DailyData();
                dailyData.setTimeMillis(cursorCal.getTimeInMillis());
                dailyData.setYear(year);
                dailyData.setMonth(month);
                dailyData.setDayOfMonth(day);
                dailyData.setAmount(0);
                result.add(dailyData);
            }
            cursorCal.add(Calendar.DAY_OF_MONTH, 1);
        }

        return result;
    }

    /**
     * 补全起止日期内月记录数据，若有自然月没有记录，以空数据补全
     *
     * @param startDate       开始日期
     * @param endDate         结束日期
     * @param monthlyDataList 源数据。
     * @return 补全后的数据集合
     */
    private List<MonthlyData> completeEmptyMonthlyData(long startDate, long endDate, List<MonthlyData> monthlyDataList) {
        Map<String, MonthlyData> existingMap = new HashMap<>();
        if (monthlyDataList != null) {
            for (MonthlyData item : monthlyDataList) {
                if (item.getMonth() != null) {
                    String key = item.getMonth().getYear() + "-" + item.getMonth().getMonth();
                    existingMap.put(key, item);
                }
            }
        }

        Calendar cursorCal = Calendar.getInstance();
        cursorCal.setTimeInMillis(startDate);
        cursorCal.set(Calendar.DAY_OF_MONTH, 1);
        cursorCal.set(Calendar.HOUR_OF_DAY, 0);
        cursorCal.set(Calendar.MINUTE, 0);
        cursorCal.set(Calendar.SECOND, 0);
        cursorCal.set(Calendar.MILLISECOND, 0);

        Calendar endCal = Calendar.getInstance();
        endCal.setTimeInMillis(endDate);
        endCal.set(Calendar.DAY_OF_MONTH, 1);
        endCal.set(Calendar.HOUR_OF_DAY, 0);
        endCal.set(Calendar.MINUTE, 0);
        endCal.set(Calendar.SECOND, 0);
        endCal.set(Calendar.MILLISECOND, 0);

        List<MonthlyData> result = new ArrayList<>();
        while (!cursorCal.after(endCal)) {
            int year = cursorCal.get(Calendar.YEAR);
            int month = cursorCal.get(Calendar.MONTH) + 1;
            String key = year + "-" + month;

            MonthlyData existing = existingMap.get(key);
            if (existing != null) {
                result.add(existing);
            } else {
                MonthlyData monthlyData = new MonthlyData();
                monthlyData.setMonth(new Month(year, month));
                monthlyData.setAmount(0);
                result.add(monthlyData);
            }
            cursorCal.add(Calendar.MONTH, 1);
        }

        return result;
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_CREATE)
    public void onCreate(LifecycleOwner owner) {
        Intent intent = ((Activity) owner).getIntent();
        int year = intent.getIntExtra(TallyChartActivity.EXTRA_YEAR, -1);
        int month = intent.getIntExtra(TallyChartActivity.EXTRA_MONTH, -1);

        // 初始化起始时间
        mStartDate = Calendar.getInstance();
        mEndDate = Calendar.getInstance();
        // 默认起始时间：当月
        int currentYear = mStartDate.get(Calendar.YEAR);
        int currentMonth = mStartDate.get(Calendar.MONTH) + 1;
        // 如果指定月份，使用指定的月份为起始时间
        if (year > 0 && month > 0) {
            currentYear = year;
            currentMonth = month;
        }
        Pair<Long, Long> currentMonthRange = DateUtils.monthDateRange(currentYear, currentMonth);

        // 默认显示时间为当前月
        mStartDate.setTimeInMillis(currentMonthRange.first);
        mEndDate.setTimeInMillis(currentMonthRange.second);

        // 初始化数据
        init();
        refreshData();
    }
}
