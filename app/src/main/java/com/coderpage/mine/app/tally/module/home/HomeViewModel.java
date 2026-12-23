package com.coderpage.mine.app.tally.module.home;

import android.app.Activity;
import android.app.Application;
import android.arch.lifecycle.AndroidViewModel;
import android.arch.lifecycle.Lifecycle;
import android.arch.lifecycle.LifecycleObserver;
import android.arch.lifecycle.LifecycleOwner;
import android.arch.lifecycle.LiveData;
import android.arch.lifecycle.MutableLiveData;
import android.arch.lifecycle.OnLifecycleEvent;
import android.databinding.ObservableField;
import android.support.v4.app.FragmentActivity;
import android.util.Pair;

import com.coderpage.mine.app.tally.common.utils.TallyUtils;
import com.coderpage.mine.app.tally.eventbus.EventRecordAdd;
import com.coderpage.mine.app.tally.eventbus.EventRecordDelete;
import com.coderpage.mine.app.tally.eventbus.EventRecordUpdate;
import com.coderpage.mine.app.tally.module.edit.RecordEditActivity;
import com.coderpage.mine.app.tally.module.home.model.HomeDisplayData;
import com.coderpage.mine.app.tally.module.home.model.HomeMonthModel;
import com.coderpage.mine.app.tally.module.home.model.HomeTodayDayRecordsModel;
import com.coderpage.mine.app.tally.persistence.model.Record;
import com.coderpage.mine.app.tally.persistence.preference.SettingPreference;
import com.coderpage.mine.app.tally.ui.dialog.MenuDialog;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * @author lc. 2018-07-08 15:24
 * @since 0.6.0
 */

public class HomeViewModel extends AndroidViewModel implements LifecycleObserver {

    /** 是否隐藏金额 */
    private ObservableField<Boolean> mHideMoney = new ObservableField<>(false);
    /** 刷新状态 */
    private MutableLiveData<Boolean> mRefreshing = new MutableLiveData<>();

    /** 首页数据列表 */
    private MutableLiveData<List<HomeDisplayData>> mDataList = new MutableLiveData<>();

    private HomRepository mRepository;

    public HomeViewModel(Application application) {
        super(application);
        mRepository = new HomRepository();
        mHideMoney.set(SettingPreference.getHideMoney(application));
        refresh();
    }

    public ObservableField<Boolean> getHideMoney() {
        return mHideMoney;
    }

    LiveData<Boolean> observableRefreshing() {
        return mRefreshing;
    }

    LiveData<List<HomeDisplayData>> observableDataList() {
        return mDataList;
    }

    /** 显示 or 隐藏金额点击 */
    public void onShowOrHideMoneyClick() {
        Boolean hideMoney = mHideMoney.get();
        hideMoney = hideMoney == null ? false : hideMoney;
        mHideMoney.set(!hideMoney);
        SettingPreference.setHideMoney(getApplication(), !hideMoney);
    }

    /** 添加新纪录点击 */
    public void onAddNewRecordClick(Activity activity) {
        RecordEditActivity.openAsAddNewExpense(activity);
    }

    /** 底部菜单按钮点击 */
    public void onBottomMenuClick(FragmentActivity activity) {
        MenuDialog.show(activity);
    }

    /** 刷新首页数据 */
    void refresh() {
        if (mRefreshing.getValue() != null && mRefreshing.getValue()) {
            return;
        }
        mRepository.loadCurrentMonthExpenseData(result -> {
            mRefreshing.setValue(false);
            if (result.isOk()) {
                double monthExpenseTotalAmount = mRepository.getCurrentMonthExpenseTotalAmount();
                double monthInComeTotalAmount = mRepository.getCurrentMonthInComeTotalAmount();
                List<Pair<String, Double>> categoryExpenseTotal = mRepository.getCategoryExpenseTotal();
                List<Record> monthRecordList = mRepository.getCurrentMonthRecordList();

                HomeMonthModel monthModel = new HomeMonthModel();
                monthModel.setMonthExpenseAmount(monthExpenseTotalAmount);
                monthModel.setMonthInComeAmount(monthInComeTotalAmount);
                monthModel.setMonthCategoryExpenseData(categoryExpenseTotal);

                List<HomeDisplayData> dataList = new ArrayList<>();
                dataList.add(new HomeDisplayData(HomeDisplayData.TYPE_MONTH_INFO, monthModel));

                if (monthRecordList == null || monthRecordList.isEmpty()) {
                    HomeTodayDayRecordsModel emptyHeader = new HomeTodayDayRecordsModel();
                    emptyHeader.setDateKey("empty");
                    emptyHeader.setDateTitle("本月暂无流水");
                    emptyHeader.setSummaryText("点击下方「记一笔」开始记账");
                    dataList.add(new HomeDisplayData(HomeDisplayData.TYPE_RECENT_DAY_INFO, emptyHeader));
                } else {
                    // 将本月记录按自然日分组（保持最新日期在前）
                    Calendar todayCal = Calendar.getInstance();
                    int todayYear = todayCal.get(Calendar.YEAR);
                    int todayMonth = todayCal.get(Calendar.MONTH) + 1;
                    int todayDay = todayCal.get(Calendar.DAY_OF_MONTH);
                    int todayDayOfYear = todayCal.get(Calendar.DAY_OF_YEAR);
                    String todayKey = String.format(Locale.US, "%04d-%02d-%02d", todayYear, todayMonth, todayDay);

                    Calendar yesterdayCal = Calendar.getInstance();
                    yesterdayCal.add(Calendar.DAY_OF_YEAR, -1);
                    int yesterdayYear = yesterdayCal.get(Calendar.YEAR);
                    int yesterdayDayOfYear = yesterdayCal.get(Calendar.DAY_OF_YEAR);

                    Calendar recordCal = Calendar.getInstance();
                    Map<String, List<Record>> dayGroupMap = new LinkedHashMap<>();
                    for (Record record : monthRecordList) {
                        recordCal.setTimeInMillis(record.getTime());
                        String key = String.format(Locale.US, "%04d-%02d-%02d",
                                recordCal.get(Calendar.YEAR),
                                recordCal.get(Calendar.MONTH) + 1,
                                recordCal.get(Calendar.DAY_OF_MONTH));
                        List<Record> dayRecords = dayGroupMap.get(key);
                        if (dayRecords == null) {
                            dayRecords = new ArrayList<>();
                            dayGroupMap.put(key, dayRecords);
                        }
                        dayRecords.add(record);
                    }

                    boolean hasTodayRecords = dayGroupMap.containsKey(todayKey);
                    boolean hasPastRecords = false;
                    for (String k : dayGroupMap.keySet()) {
                        if (!todayKey.equals(k)) {
                            hasPastRecords = true;
                            break;
                        }
                    }

                    // 即使今天没有任何账单记录，也保留「今天」区块并在下方留出空白分界，把昨日及往日记录下移
                    if (!hasTodayRecords && hasPastRecords) {
                        HomeTodayDayRecordsModel todayEmptyHeader = new HomeTodayDayRecordsModel();
                        todayEmptyHeader.setDateKey(todayKey);
                        todayEmptyHeader.setDateTitle(todayMonth + "月" + todayDay + "日 今天");
                        todayEmptyHeader.setSummaryText("今日暂无记录");
                        dataList.add(new HomeDisplayData(HomeDisplayData.TYPE_RECENT_DAY_INFO, todayEmptyHeader));
                        dataList.add(new HomeDisplayData(HomeDisplayData.TYPE_HISTORY_DIVIDER, Boolean.TRUE));
                    }

                    boolean historyDividerInserted = !hasTodayRecords && hasPastRecords;
                    for (Map.Entry<String, List<Record>> entry : dayGroupMap.entrySet()) {
                        String dateKey = entry.getKey();
                        boolean isTodayGroup = todayKey.equals(dateKey);

                        // 在今日记录结束后、第一条非今日（昨日或更早）记录前插入明显分界线与留白
                        if (!isTodayGroup && !historyDividerInserted) {
                            dataList.add(new HomeDisplayData(HomeDisplayData.TYPE_HISTORY_DIVIDER, Boolean.FALSE));
                            historyDividerInserted = true;
                        }

                        List<Record> dayRecords = entry.getValue();
                        double dayExpense = 0D;
                        double dayIncome = 0D;
                        for (Record r : dayRecords) {
                            if (r.getType() == Record.TYPE_EXPENSE) {
                                dayExpense += r.getAmount();
                            } else if (r.getType() == Record.TYPE_INCOME) {
                                dayIncome += r.getAmount();
                            }
                        }

                        recordCal.setTimeInMillis(dayRecords.get(0).getTime());
                        String dateTitle = formatDayTitle(recordCal, todayYear, todayDayOfYear,
                                yesterdayYear, yesterdayDayOfYear);
                        String summaryText = formatDaySummary(dayExpense, dayIncome);

                        HomeTodayDayRecordsModel dayHeader = new HomeTodayDayRecordsModel();
                        dayHeader.setDateKey(dateKey);
                        dayHeader.setDateTitle(dateTitle);
                        dayHeader.setSummaryText(summaryText);
                        dayHeader.setToadyExpenseAmount(dayExpense);
                        dayHeader.setTodayIncomeAmount(dayIncome);

                        dataList.add(new HomeDisplayData(HomeDisplayData.TYPE_RECENT_DAY_INFO, dayHeader));
                        for (Record r : dayRecords) {
                            dataList.add(new HomeDisplayData(HomeDisplayData.TYPE_RECORD_ITEM, r));
                        }
                    }
                }
                mDataList.setValue(dataList);
            }
        });
    }

    private String formatDayTitle(Calendar cal, int todayYear, int todayDayOfYear,
                                  int yesterdayYear, int yesterdayDayOfYear) {
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH) + 1;
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int dayOfYear = cal.get(Calendar.DAY_OF_YEAR);

        String suffix;
        if (year == todayYear && dayOfYear == todayDayOfYear) {
            suffix = "今天";
        } else if (year == yesterdayYear && dayOfYear == yesterdayDayOfYear) {
            suffix = "昨天";
        } else {
            String[] weekDays = new String[]{"周日", "周一", "周二", "周三", "周四", "周五", "周六"};
            int dow = cal.get(Calendar.DAY_OF_WEEK) - 1;
            suffix = (dow >= 0 && dow < weekDays.length) ? weekDays[dow] : "";
        }
        return month + "月" + day + "日 " + suffix;
    }

    private String formatDaySummary(double dayExpense, double dayIncome) {
        StringBuilder sb = new StringBuilder();
        if (dayExpense > 0 || dayIncome <= 0) {
            sb.append("支出 ¥").append(TallyUtils.formatDisplayMoney(dayExpense));
        }
        if (dayIncome > 0) {
            if (sb.length() > 0) {
                sb.append("  ");
            }
            sb.append("收入 ¥").append(TallyUtils.formatDisplayMoney(dayIncome));
        }
        return sb.toString();
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_CREATE)
    public void onCreate(LifecycleOwner owner) {
        EventBus.getDefault().register(this);
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    public void onDestroy(LifecycleOwner owner) {
        EventBus.getDefault().unregister(this);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventRecordAdd(EventRecordAdd event) {
        refresh();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventRecordUpdate(EventRecordUpdate event) {
        refresh();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventRecordDelete(EventRecordDelete event) {
        refresh();
    }
}
