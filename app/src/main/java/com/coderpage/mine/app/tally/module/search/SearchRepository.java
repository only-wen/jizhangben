package com.coderpage.mine.app.tally.module.search;

import android.text.TextUtils;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.coderpage.base.common.Callback;
import com.coderpage.base.common.IError;
import com.coderpage.base.common.SimpleCallback;
import com.coderpage.concurrency.MineExecutors;
import com.coderpage.mine.app.tally.module.records.RecordQuery;
import com.coderpage.mine.app.tally.persistence.model.Record;
import com.coderpage.mine.app.tally.persistence.sql.TallyDatabase;
import com.coderpage.mine.app.tally.persistence.sql.dao.RecordDao;
import com.coderpage.mine.persistence.database.MineDatabase;
import com.coderpage.mine.persistence.entity.KeyValue;

import java.util.ArrayList;
import java.util.List;

/**
 * @author lc. 2019-03-27 23:37
 * @since 0.6.0
 *
 * 搜索页数据
 */

class SearchRepository {
    static class SearchSummary {
        final int totalCount;
        final double totalExpense;
        final double totalIncome;

        SearchSummary(int totalCount, double totalExpense, double totalIncome) {
            this.totalCount = totalCount;
            this.totalExpense = totalExpense;
            this.totalIncome = totalIncome;
        }
    }

    /**
     * 查询记录（支持排序与可选日期区间筛选）
     *
     * @param page      页号
     * @param pageSize  每页数量
     * @param keyWord   关键字
     * @param sortOrder 排序方式
     * @param startTime 区间开始时间（<= 0 表示不限制）
     * @param endTime   区间结束时间（<= 0 表示不限制）
     * @param callback  回调
     */
    void queryRecords(int page, int pageSize, String keyWord, int sortOrder,
                      long startTime, long endTime, Callback<List<Record>, IError> callback) {
        MineExecutors.ioExecutor().execute(() -> {
            long limit = pageSize;
            long offset = ((page - 1) * pageSize);
            String pattern = "%" + keyWord + "%";
            RecordDao recordDao = TallyDatabase.getInstance().recordDao();
            boolean hasRange = startTime > 0 && endTime > 0;

            List<Record> recordList;
            if (hasRange) {
                if (sortOrder == RecordQuery.SORT_AMOUNT_DESC) {
                    recordList = recordDao.queryByKeyWordBetweenOrderByAmountDesc(pattern, startTime, endTime, limit, offset);
                } else if (sortOrder == RecordQuery.SORT_AMOUNT_ASC) {
                    recordList = recordDao.queryByKeyWordBetweenOrderByAmountAsc(pattern, startTime, endTime, limit, offset);
                } else {
                    recordList = recordDao.queryByKeyWordBetween(pattern, startTime, endTime, limit, offset);
                }
            } else {
                if (sortOrder == RecordQuery.SORT_AMOUNT_DESC) {
                    recordList = recordDao.queryByKeyWordOrderByAmountDesc(pattern, limit, offset);
                } else if (sortOrder == RecordQuery.SORT_AMOUNT_ASC) {
                    recordList = recordDao.queryByKeyWordOrderByAmountAsc(pattern, limit, offset);
                } else {
                    recordList = recordDao.queryByKeyWord(pattern, limit, offset);
                }
            }
            callback.success(recordList);
        });
    }

    /**
     * 统计所有匹配关键字记录的总笔数、总支出、总收入（支持可选日期区间）
     */
    void querySummary(String keyWord, long startTime, long endTime, SimpleCallback<SearchSummary> callback) {
        MineExecutors.ioExecutor().execute(() -> {
            String pattern = "%" + keyWord + "%";
            boolean hasRange = startTime > 0 && endTime > 0;
            RecordDao recordDao = TallyDatabase.getInstance().recordDao();
            List<Record> allList = hasRange
                    ? recordDao.queryAllByKeyWordBetween(pattern, startTime, endTime)
                    : recordDao.queryAllByKeyWord(pattern);
            int count = allList == null ? 0 : allList.size();
            double expense = 0D;
            double income = 0D;
            if (allList != null) {
                for (Record record : allList) {
                    if (record.getType() == Record.TYPE_EXPENSE) {
                        expense += record.getAmount();
                    } else if (record.getType() == Record.TYPE_INCOME) {
                        income += record.getAmount();
                    }
                }
            }
            SearchSummary summary = new SearchSummary(count, expense, income);
            MineExecutors.executeOnUiThread(() -> callback.success(summary));
        });
    }

    /**
     * 读取搜索历史
     *
     * @param callback 回调
     */
    void loadSearchHistory(SimpleCallback<List<String>> callback) {
        MineExecutors.ioExecutor().execute(() -> {
            String key = "tally_search_history_list";
            KeyValue keyValue = MineDatabase.getInstance().keyValueDao().query(key);

            if (keyValue == null || TextUtils.isEmpty(keyValue.getValue())) {
                MineExecutors.executeOnUiThread(() -> callback.success(new ArrayList<>()));
                return;
            }
            try {
                List<String> list = JSONArray.parseArray(keyValue.getValue(), String.class);
                MineExecutors.executeOnUiThread(() -> callback.success(list));
            } catch (Exception e) {
                MineExecutors.executeOnUiThread(() -> callback.success(new ArrayList<>()));
            }
        });
    }

    /**
     * 保存搜索历史
     *
     * @param callback 回调
     */
    void saveSearchHistory(List<String> list, SimpleCallback<Void> callback) {
        MineExecutors.ioExecutor().execute(() -> {
            String key = "tally_search_history_list";
            String value = JSON.toJSONString(list);

            KeyValue keyValue = new KeyValue(key, value);
            MineDatabase.getInstance().keyValueDao().insert(keyValue);

            MineExecutors.executeOnUiThread(() -> callback.success(null));
        });
    }
}
