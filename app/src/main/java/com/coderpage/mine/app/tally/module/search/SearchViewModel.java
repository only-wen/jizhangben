package com.coderpage.mine.app.tally.module.search;

import android.app.Activity;
import android.app.Application;
import android.arch.lifecycle.Lifecycle;
import android.arch.lifecycle.LifecycleObserver;
import android.arch.lifecycle.LifecycleOwner;
import android.arch.lifecycle.LiveData;
import android.arch.lifecycle.MutableLiveData;
import android.arch.lifecycle.OnLifecycleEvent;
import android.databinding.Observable;
import android.databinding.ObservableBoolean;
import android.databinding.ObservableField;
import android.os.Handler;
import android.support.annotation.Nullable;
import android.text.TextUtils;

import com.coderpage.base.common.Callback;
import com.coderpage.base.common.IError;
import com.coderpage.base.utils.ArrayUtils;
import com.coderpage.base.utils.CommonUtils;
import com.coderpage.framework.BaseViewModel;
import com.coderpage.mine.app.tally.common.utils.BaseLoadDelegate;
import com.coderpage.mine.app.tally.common.utils.TallyUtils;
import com.coderpage.mine.app.tally.eventbus.EventRecordAdd;
import com.coderpage.mine.app.tally.eventbus.EventRecordDelete;
import com.coderpage.mine.app.tally.eventbus.EventRecordUpdate;
import com.coderpage.mine.app.tally.module.records.RecordQuery;
import com.coderpage.mine.app.tally.persistence.model.Record;
import com.coderpage.mine.app.tally.ui.widget.DateRangeSelectDialog;
import com.coderpage.mine.app.tally.utils.DateUtils;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * @author lc. 2019-03-27 23:27
 * @since 0.6.0
 *
 * 搜索页 ViewModel
 */

public class SearchViewModel extends BaseViewModel implements LifecycleObserver {

    /** 最近一次搜索的时间，用于控制搜索的频率 */
    private long mLastSearchTimestamp;

    /** 是否显示搜索结果页 */
    private ObservableBoolean mShowSearchResult = new ObservableBoolean(false);
    /** 是否显示汇总栏 */
    private ObservableBoolean mShowSummaryBar = new ObservableBoolean(false);
    /** 搜索汇总文案 */
    private ObservableField<String> mSummaryText = new ObservableField<>("");
    /** 排序按钮文案 */
    private ObservableField<String> mSortLabel = new ObservableField<>("时间↓");
    /** 是否设置了日期区间筛选 */
    private ObservableBoolean mHasDateFilter = new ObservableBoolean(false);
    /** 日期区间筛选文案 */
    private ObservableField<String> mDateRangeLabel = new ObservableField<>("全部时间 ▾");
    /** 当前排序方式 */
    private int mSortOrder = RecordQuery.SORT_TIME_DESC;
    /** 筛选区间起止时间（0 表示不限） */
    private long mFilterStartTime = 0L;
    private long mFilterEndTime = 0L;
    /** 搜索关键字 */
    private ObservableField<String> mSearchKeyWord = new ObservableField<>();

    /** 搜索历史列表 */
    private MutableLiveData<List<String>> mSearchHistoryList = new MutableLiveData<>();
    /** 搜索结果列表 */
    private MutableLiveData<List<Record>> mSearchResultList = new MutableLiveData<>();
    /** 滚动到顶部事件 */
    private MutableLiveData<Integer> mScrollToTopEvent = new MutableLiveData<>();

    private Handler mHandler;
    private Runnable mSearchPendingTask = this::search;
    private SearchRepository mRepository;
    private BaseLoadDelegate<Record> mLoadDelegate;

    public SearchViewModel(Application application) {
        super(application);
        mHandler = new Handler();
        mRepository = new SearchRepository();
        mLoadDelegate = new BaseLoadDelegate<Record>(15) {
            @Override
            public void requestData(int page, int pageSize, Callback<List<Record>, IError> callback) {
                String keyword = mSearchKeyWord.get();
                mRepository.queryRecords(page, pageSize, keyword, mSortOrder,
                        mFilterStartTime, mFilterEndTime, callback);
            }

            @Override
            public void onRequestFinish(RequestType type, List<Record> dataList, @Nullable IError error) {
                if (error != null) {
                    showToastShort(error.msg());
                    return;
                }
                mSearchResultList.postValue(new ArrayList<>(dataList));
            }
        };
        mSearchKeyWord.addOnPropertyChangedCallback(new Observable.OnPropertyChangedCallback() {
            @Override
            public void onPropertyChanged(Observable sender, int propertyId) {
                String keyword = mSearchKeyWord.get();
                if (TextUtils.isEmpty(keyword)) {
                    // 搜索框为空，隐藏搜索结果。显示搜索历史记录
                    mHandler.removeCallbacks(mSearchPendingTask);
                    mShowSearchResult.set(false);
                    mShowSummaryBar.set(false);
                }
                // 搜索框有内容，检索数据
                else {
                    mHandler.removeCallbacks(mSearchPendingTask);
                    mHandler.postDelayed(mSearchPendingTask, 500);
                }
            }
        });
        // 读取历史记录
        loadSearchHistory();
    }

    public ObservableBoolean getShowSearchResult() {
        return mShowSearchResult;
    }

    public ObservableBoolean getShowSummaryBar() {
        return mShowSummaryBar;
    }

    public ObservableField<String> getSummaryText() {
        return mSummaryText;
    }

    public ObservableField<String> getSortLabel() {
        return mSortLabel;
    }

    public ObservableBoolean getHasDateFilter() {
        return mHasDateFilter;
    }

    public ObservableField<String> getDateRangeLabel() {
        return mDateRangeLabel;
    }

    public ObservableField<String> getSearchKeyWord() {
        return mSearchKeyWord;
    }

    LiveData<List<String>> getSearchHistoryList() {
        return mSearchHistoryList;
    }

    LiveData<List<Record>> getSearchResultList() {
        return mSearchResultList;
    }

    LiveData<Integer> getScrollToTopEvent() {
        return mScrollToTopEvent;
    }

    /** 切换搜索结果排序方式：时间↓ -> 金额↓ -> 金额↑ */
    public void onToggleSortClick() {
        if (mSortOrder == RecordQuery.SORT_TIME_DESC) {
            mSortOrder = RecordQuery.SORT_AMOUNT_DESC;
            mSortLabel.set("金额↓");
            showToastShort("已按金额从大到小排序");
        } else if (mSortOrder == RecordQuery.SORT_AMOUNT_DESC) {
            mSortOrder = RecordQuery.SORT_AMOUNT_ASC;
            mSortLabel.set("金额↑");
            showToastShort("已按金额从小到大排序");
        } else {
            mSortOrder = RecordQuery.SORT_TIME_DESC;
            mSortLabel.set("时间↓");
            showToastShort("已按时间排序");
        }
        mLoadDelegate.refresh(result -> mScrollToTopEvent.postValue(mSortOrder));
    }

    /** 选择搜索结果的日期区间 */
    public void onSelectDateRangeClick(Activity activity) {
        long initStart = mFilterStartTime > 0 ? mFilterStartTime : DateUtils.currentMonthStartUnixTime();
        long initEnd = mFilterEndTime > 0 ? mFilterEndTime : DateUtils.todayEndUnixTime();
        if (initStart > initEnd) {
            initStart = DateUtils.todayStartUnixTime();
            initEnd = DateUtils.todayEndUnixTime();
        }
        new DateRangeSelectDialog(activity, initStart, initEnd, (startMillis, endMillis) -> {
            mFilterStartTime = startMillis;
            mFilterEndTime = endMillis;
            mHasDateFilter.set(true);
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            String startStr = sdf.format(new Date(startMillis));
            String endStr = sdf.format(new Date(endMillis));
            mDateRangeLabel.set(startStr.equals(endStr) ? startStr : (startStr + " ~ " + endStr));

            String keyword = mSearchKeyWord.get();
            if (!TextUtils.isEmpty(keyword)) {
                refreshSummary(keyword);
                mLoadDelegate.refresh(result -> mScrollToTopEvent.postValue(mSortOrder));
            }
        }).show();
    }

    /** 清除日期区间筛选，恢复全部时间 */
    public void onClearDateRangeClick() {
        mFilterStartTime = 0L;
        mFilterEndTime = 0L;
        mHasDateFilter.set(false);
        mDateRangeLabel.set("全部时间 ▾");
        String keyword = mSearchKeyWord.get();
        if (!TextUtils.isEmpty(keyword)) {
            refreshSummary(keyword);
            mLoadDelegate.refresh(result -> mScrollToTopEvent.postValue(mSortOrder));
        }
    }

    void refresh() {
        String keyword = mSearchKeyWord.get();
        if (!TextUtils.isEmpty(keyword)) {
            refreshSummary(keyword);
        }
        mLoadDelegate.refresh();
    }

    void load() {
        mLoadDelegate.load();
    }

    void loadMore() {
        mLoadDelegate.loadMore();
    }

    LiveData<Boolean> getRefreshing() {
        return mLoadDelegate.getRefreshing();
    }

    LiveData<Boolean> getLoadingMore() {
        return mLoadDelegate.getLoadingMore();
    }

    LiveData<Integer> getLoadingStatus() {
        return mLoadDelegate.getLoadingStatus();
    }

    /** 搜索点击 */
    public void onSearchClick() {
        mHandler.removeCallbacks(mSearchPendingTask);
        search();
    }

    /** 历史搜索记录 item 点击 */
    public void onSearchHistoryItemClick(String history) {
        mSearchKeyWord.set(history);
    }

    /** 移除搜索记录 ITEM */
    public void onRemoveHistoryItemClick(String history) {
        List<String> searchHistoryList = mSearchHistoryList.getValue();
        searchHistoryList = searchHistoryList == null ? new ArrayList<>() : searchHistoryList;
        ArrayUtils.remove(searchHistoryList, item -> CommonUtils.isEqual(item, history));
        // 缓存到本地
        mRepository.saveSearchHistory(searchHistoryList,
                // 缓存成功，刷新列表
                v -> loadSearchHistory());
    }

    /** 清除搜索历史点击 */
    public void onClearSearchHistoryClick() {
        mRepository.saveSearchHistory(new ArrayList<>(), v -> {
            // 清除完成后 刷新搜索历史记录
            loadSearchHistory();
        });
    }

    private void search() {
        String kewWord = mSearchKeyWord.get();
        if (TextUtils.isEmpty(kewWord)) {
            showToastShort("请先输入搜索内容");
            return;
        }
        refreshSummary(kewWord);
        mLoadDelegate.refresh(result -> {
            // 显示搜索结果
            mShowSearchResult.set(true);
            // 缓存搜索历史记录
            addSearchHistory(kewWord);
        });
    }

    /** 刷新搜索结果汇总栏 */
    private void refreshSummary(String keyWord) {
        final long reqStart = mFilterStartTime;
        final long reqEnd = mFilterEndTime;
        mRepository.querySummary(keyWord, reqStart, reqEnd, summary -> {
            if (!CommonUtils.isEqual(keyWord, mSearchKeyWord.get())
                    || reqStart != mFilterStartTime || reqEnd != mFilterEndTime) {
                return;
            }
            if (summary == null || summary.totalCount <= 0) {
                mShowSummaryBar.set(false);
                mSummaryText.set("");
                return;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("共").append(summary.totalCount).append("笔");
            if (summary.totalExpense > 0 || summary.totalIncome <= 0) {
                sb.append("  支出 ¥").append(TallyUtils.formatDisplayMoney(summary.totalExpense));
            }
            if (summary.totalIncome > 0) {
                sb.append("  收入 ¥").append(TallyUtils.formatDisplayMoney(summary.totalIncome));
            }
            mSummaryText.set(sb.toString());
            mShowSummaryBar.set(true);
        });
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_CREATE)
    public void onCreate(LifecycleOwner owner) {
        EventBus.getDefault().register(this);
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    public void onDestroy(LifecycleOwner owner) {
        EventBus.getDefault().unregister(this);
        mHandler.removeCallbacks(mSearchPendingTask);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventRecordAdd(EventRecordAdd event) {
        refreshIfShowingResult();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventRecordUpdate(EventRecordUpdate event) {
        refreshIfShowingResult();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventRecordDelete(EventRecordDelete event) {
        refreshIfShowingResult();
    }

    private void refreshIfShowingResult() {
        String keyword = mSearchKeyWord.get();
        if (mShowSearchResult.get() && !TextUtils.isEmpty(keyword)) {
            refreshSummary(keyword);
            mLoadDelegate.refreshAllBackground();
        }
    }

    /** 加载搜索历史记录 */
    private void loadSearchHistory() {
        mRepository.loadSearchHistory(historyList -> {
            mSearchHistoryList.setValue(historyList);
        });
    }

    /** 添加搜索记录 */
    private void addSearchHistory(String keyWord) {
        if (TextUtils.isEmpty(keyWord)) {
            return;
        }
        List<String> searchHistoryList = mSearchHistoryList.getValue();
        searchHistoryList = searchHistoryList == null ? new ArrayList<>() : searchHistoryList;
        // 移除之前的，添加到第一个位置
        ArrayUtils.remove(searchHistoryList, item -> CommonUtils.isEqual(item, keyWord));
        // 添加到列表中
        searchHistoryList.add(0, keyWord);
        // 历史记录不得超过 10
        int maxCacheSize = 10;
        if (searchHistoryList.size() > maxCacheSize) {
            searchHistoryList = searchHistoryList.subList(0, maxCacheSize);
        }
        // 缓存到本地
        mRepository.saveSearchHistory(searchHistoryList,
                // 缓存成功，刷新列表
                v -> loadSearchHistory());
    }
}
