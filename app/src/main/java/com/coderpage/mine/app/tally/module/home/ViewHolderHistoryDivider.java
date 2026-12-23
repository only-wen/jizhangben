package com.coderpage.mine.app.tally.module.home;

import android.view.View;

import com.coderpage.base.utils.UIUtils;
import com.coderpage.mine.R;
import com.coderpage.mine.app.tally.module.home.model.HomeDisplayData;

/**
 * 首页「今天」与「往日记录」之间的分界与留白 ViewHolder
 */
class ViewHolderHistoryDivider extends BaseViewHolder {

    private final View mContainer;

    ViewHolderHistoryDivider(View itemView) {
        super(itemView);
        mContainer = itemView.findViewById(R.id.lyHistoryDivider);
    }

    @Override
    void bindData(HomeDisplayData data) {
        if (mContainer == null) {
            return;
        }
        // 如果今天没有记录，上方留出更明显的空白（60dp），让昨日及往日记录明显下移
        // 如果今天已有记录，在今日最后一条记录与往日记录之间留出 32dp 清晰分界
        boolean isTodayEmpty = data != null && Boolean.TRUE.equals(data.getInternal());
        int topPaddingDp = isTodayEmpty ? 60 : 32;
        int horizontalPx = mContainer.getContext().getResources().getDimensionPixelSize(R.dimen.padding_normal);
        int topPx = UIUtils.dp2px(mContainer.getContext(), topPaddingDp);
        int bottomPx = UIUtils.dp2px(mContainer.getContext(), 6);
        mContainer.setPadding(horizontalPx, topPx, horizontalPx, bottomPx);
    }
}
