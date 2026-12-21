package com.coderpage.mine.app.tally.module.home.model;

import com.coderpage.mine.app.tally.common.utils.TallyUtils;

/**
 * @author lc. 2018-07-11 20:32
 * @since 0.6.0
 *
 * 首页今日消费总览模块数据
 */

public class HomeTodayDayRecordsModel {

    /** 近3日新增账单数量 */
    private int recent3DayRecordsCount;
    /** 今日消费金额 */
    private double toadyExpenseAmount;
    /** 今日收入金额 */
    private double todayIncomeAmount;
    /** 分组日期唯一标识（如 2026-12-21） */
    private String dateKey = "";
    /** 分组日期标题（如 12月21日 今天） */
    private String dateTitle = "";
    /** 当日收支小计文案（如 支出 ¥48.00  收入 ¥5000.00） */
    private String summaryText = "";

    public String getDateKey() {
        return dateKey;
    }

    public void setDateKey(String dateKey) {
        this.dateKey = dateKey;
    }

    public String getDateTitle() {
        return dateTitle;
    }

    public void setDateTitle(String dateTitle) {
        this.dateTitle = dateTitle;
    }

    public String getSummaryText() {
        return summaryText;
    }

    public void setSummaryText(String summaryText) {
        this.summaryText = summaryText;
    }

    public int getRecent3DayRecordsCount() {
        return recent3DayRecordsCount;
    }

    public void setRecent3DayRecordsCount(int recent3DayRecordsCount) {
        this.recent3DayRecordsCount = recent3DayRecordsCount;
    }

    public double getToadyExpenseAmount() {
        return toadyExpenseAmount;
    }

    public void setToadyExpenseAmount(double toadyExpenseAmount) {
        this.toadyExpenseAmount = toadyExpenseAmount;
    }

    public double getTodayIncomeAmount() {
        return todayIncomeAmount;
    }

    public void setTodayIncomeAmount(double todayIncomeAmount) {
        this.todayIncomeAmount = todayIncomeAmount;
    }

    public String getDisplayExpenseAmount() {
        return "¥" + TallyUtils.formatDisplayMoney(toadyExpenseAmount);
    }

    public String getDisplayIncomeAmount() {
        return "¥" + TallyUtils.formatDisplayMoney(todayIncomeAmount);
    }
}
