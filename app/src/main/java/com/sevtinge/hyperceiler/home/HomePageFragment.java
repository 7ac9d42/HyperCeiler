package com.sevtinge.hyperceiler.home;

import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Message;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.ActionMode;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.sevtinge.hyperceiler.R;
import com.sevtinge.hyperceiler.common.log.AndroidLog;
import com.sevtinge.hyperceiler.common.log.LogStatusManager;
import com.sevtinge.hyperceiler.home.adapter.HeaderAdapter;
import com.sevtinge.hyperceiler.home.adapter.ProxyHeaderViewAdapter;
import com.sevtinge.hyperceiler.home.banner.BannerCallback;
import com.sevtinge.hyperceiler.home.banner.HomePageBannerManager;
import com.sevtinge.hyperceiler.home.base.BasePreferenceFragment;
import com.sevtinge.hyperceiler.home.order.OnCompleteCallBack;
import com.sevtinge.hyperceiler.home.utils.HeaderManager;
import com.sevtinge.hyperceiler.home.utils.IntentUtils;
import com.sevtinge.hyperceiler.home.utils.SearchHistorySPUtils;
import com.sevtinge.hyperceiler.search.SearchHelper;
import com.sevtinge.hyperceiler.search.SearchResultAdapter;
import com.sevtinge.hyperceiler.search.widget.FlowLayout;
import com.sevtinge.hyperceiler.utils.DialogHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import fan.core.utils.MiuiBlurUtils;
import fan.internal.utils.ViewUtils;
import fan.nestedheader.widget.NestedHeaderLayout;
import fan.recyclerview.card.CardItemDecoration;
import fan.recyclerview.widget.RecyclerView;
import fan.theme.token.ContainerToken;
import fan.view.ActionModeAnimationListener;
import fan.view.SearchActionMode;

public class HomePageFragment extends BasePreferenceFragment implements OnCompleteCallBack {

    private static final String TAG = "HomePageFragment";

    public static int getHomeHeadersResourceId() {
        return R.xml.settings_header;
    }

    private volatile boolean isClicking = false;
    private volatile boolean mIsInActionMode;
    private volatile boolean mIsScrollEnableForListView = true;

    private BannerCallback mBannerCallback;

    private View mAnchorView;

    private NestedHeaderLayout mNestedHeaderLayout;

    private RecyclerView mListView;

    private String mSearchText;
    private String mSearchHistoryText;
    // null 表示当前 view 尚未加载；空列表表示已经加载或清空。
    private List<String> mSearchHistoryLists;
    private SearchResultAdapter mSearchAdapter;

    private SearchHandler mSearchHandler;

    private EditText mSearchInput;

    private View mSearchLoadingView;

    private FlowLayout mSearchHistoryFl;
    private RecyclerView mSearchResultListView;
    private NestedScrollView mSearchListLayout;

    private LinearLayout mSearchResultLinearLayout;

    private HeaderAdapter mHeaderAdapter;
    private ProxyHeaderViewAdapter mProxyAdapter;
    private String mLastHomeStateSignature;

    private SearchHistorySPUtils mSearchHistorySPUtils;
    private HandlerThread mSearchThread;

    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final Runnable mRefreshHeaderTask = this::refreshHeader;
    private final TextWatcher mTextWatcher = new TextWatcher() {

        @Override
        public void afterTextChanged(Editable s) {
            String query = s.toString().trim();
            updateSearch(query, false);
            if (!TextUtils.isEmpty(query)) {
                mSearchHistoryText = query;
            }
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            String query = (s == null) ? "" : s.toString().trim();
            mSearchText = query;
            if (TextUtils.isEmpty(query)) {
                if (mSearchResultListView != null) {
                    mSearchResultListView.setVisibility(View.GONE);
                }
                if (mSearchLoadingView != null) {
                    mSearchLoadingView.setVisibility(View.GONE);
                }
                setSearchHistoryVisiable(hasSearchHistory());
            } else {
                setSearchHistoryVisiable(false);
                if (mSearchResultListView != null) {
                    mSearchResultListView.setVisibility(View.VISIBLE);
                }
                if (mListView != null) {
                    mListView.setVisibility(View.GONE);
                }
            }
           refreshSearchResult();
        }
    };

    private final SearchActionMode.Callback mSearchCallback = new SearchActionMode.Callback() {
        @Override
        public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
            return false;
        }

        @Override
        public boolean onCreateActionMode(ActionMode mode, Menu menu) {
            getSwitchManager().hide();
            ensureSearchHistoryView();
            SearchActionMode searchActionMode = getSearchActionMode((SearchActionMode) mode);
            searchActionMode.setSearchMaskAlwaysHidden(true);
            searchActionMode.setAnchorView(mAnchorView);
            searchActionMode.setAnimateView(mListView);
            searchActionMode.setResultView(mSearchResultLinearLayout);
            searchActionMode.setAnchorApplyExtraPaddingByUser(true);

            mSearchInput = searchActionMode.getSearchInput();
            mSearchInput.setImeOptions(3);
            mSearchInput.addTextChangedListener(mTextWatcher);
            mSearchInput.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_NEXT) {
                    return true;
                }
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    processSearchHistory(v.getText().toString().trim());
                    return true;
                }
                return false;
            });
            return true;
        }

        @Override
        public void onDestroyActionMode(ActionMode mode) {
            getSwitchManager().show();
            mIsInActionMode = false;
            if (mSearchInput != null) {
                mSearchInput.removeTextChangedListener(mTextWatcher);
            }
            mSearchInput = null;
            if (mSearchResultListView != null) {
                mSearchResultListView.stopScroll();
                mSearchResultListView.setVisibility(View.GONE);
            }
            if (mSearchLoadingView != null) {
                mSearchLoadingView.setVisibility(View.GONE);
            }
            setSearchHistoryVisiable(false);
            if (mListView != null) {
                mListView.setVisibility(View.VISIBLE);
            }
            mSearchText = null;
            mSearchAdapter.refresh(null, "");
            if (mSearchHandler != null) {
                mSearchHandler.removeMessages(1);
            }
        }

        @Override
        public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
            mIsInActionMode = true;
            return false;
        }
    };

    @NonNull
    private SearchActionMode getSearchActionMode(SearchActionMode mode) {
        mode.addAnimationListener(new ActionModeAnimationListener() {

            @Override
            public void onStart(boolean z) {
                mIsScrollEnableForListView = false;
            }

            @Override
            public void onUpdate(boolean z, float f) {
                if (mSearchListLayout != null) {
                    mSearchListLayout.setAlpha(0.0f);
                }
            }

            @Override
            public void onStop(boolean z) {
                mIsScrollEnableForListView = !z;
                if (mSearchListLayout != null) {
                    mSearchListLayout.setAlpha(1.0f);
                }
                setSearchHistoryVisiable(z && TextUtils.isEmpty(mSearchText) && hasSearchHistory());
                isClicking = false;
            }
        });
        return mode;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setThemeRes(R.style.HomeNavigatorContentTheme);

        mSearchAdapter = new SearchResultAdapter();
        mSearchAdapter.setOnItemClickListener((view, ad) -> {
            processSearchHistory(mSearchHistoryText);
        });

        if (mBannerCallback == null) {
            mBannerCallback = new BannerCallback();
        }

        LogStatusManager.onHealthCheckDone(this::scheduleHeaderRefresh);
    }

    @Override
    protected int getHeadersResourceId() {
        return getHomeHeadersResourceId();
    }

    @Override
    public void onResume() {
        super.onResume();
        rebuildHomeAdapter(true);
        if (HomePageBannerManager.needsRefresh()) {
            scheduleHeaderRefresh();
        }
    }

    @Override
    public View onInflateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.home_settings, container, false);
        mSearchResultLinearLayout = v.findViewById(R.id.search_result_ll);
        mListView = v.findViewById(R.id.scroll_headers);
        mListView.setFocusable(true);
        mListView.setFocusableInTouchMode(true);
        mListView.setItemAnimator(null);
        mListView.setHasFixedSize(true);

        mSearchResultListView = v.findViewById(R.id.search_result);
        mSearchResultListView.setFocusable(true);
        mSearchResultListView.setFocusableInTouchMode(true);
        mSearchResultListView.setItemAnimator(null);
        mSearchLoadingView = v.findViewById(R.id.search_loading);
        mSearchListLayout = v.findViewById(R.id.search_history);
        mSearchHistoryFl = v.findViewById(R.id.search_history_fl);

        TextView searchHistoryClearTv = v.findViewById(R.id.search_history_clear_tv);
        searchHistoryClearTv.setOnClickListener(view -> {
            if (mSearchHistoryLists == null) return;
            mSearchHistorySPUtils.removeDateList("tagSearchHistory");
            mSearchHistoryLists.clear();
            mSearchHistoryFl.removeAllViews();
            setSearchHistoryVisiable(false);
        });
        if (mIsInActionMode) {
            ensureSearchHistoryView();
            setSearchHistoryVisiable(TextUtils.isEmpty(mSearchText) && hasSearchHistory());
        }
        return v;
    }


    public void updateSearch(String query, boolean z) {
        if (!Objects.equals(mSearchText, query) || z) {
            ensureSearchHandler();
            mSearchHandler.removeMessages(1);
            mSearchHandler.obtainMessage(1, query).sendToTarget();
            if (TextUtils.isEmpty(mSearchText)) {
                mSearchLoadingView.setVisibility(View.VISIBLE);
            }
            mSearchText = query;
        }
    }

    public void setSearchHistoryVisiable(boolean visiable) {
        if (mSearchListLayout != null) {
            mSearchListLayout.setVisibility(visiable ? View.VISIBLE : View.GONE);
            if (visiable && mListView != null) {
                mListView.setVisibility(View.GONE);
            }
        }
    }

    public void processSearchHistory(String query) {
        if (TextUtils.isEmpty(query) || mSearchHistoryLists == null) return;
        try {
            // 另一个首页可能已清空或新增；写入以此刻的存储为准，UI 回调保序，apply 异步落盘。
            List<String> history = mSearchHistorySPUtils.loadDataList("tagSearchHistory");
            history.remove(query);
            if (history.size() >= 15) {
                history.remove(0);
            }
            history.add(query);
            mSearchHistorySPUtils.saveDataList("tagSearchHistory", history);
            mSearchHistoryLists = history;
            renderSearchHistory();
        } catch (Exception e) {
            AndroidLog.e(TAG, "processSearchHistory failed", e);
        }
    }

    private boolean hasSearchHistory() {
        return mSearchHistoryLists != null && !mSearchHistoryLists.isEmpty();
    }

    private void ensureSearchHistoryView() {
        if (mSearchHistoryLists != null || mSearchHistoryFl == null) return;
        try {
            if (mSearchHistorySPUtils == null) {
                mSearchHistorySPUtils = new SearchHistorySPUtils(requireContext(), "search_history");
            }
            mSearchHistoryLists = mSearchHistorySPUtils.loadDataList("tagSearchHistory");
            renderSearchHistory();
        } catch (Exception e) {
            mSearchHistoryLists = null;
            AndroidLog.e(TAG, "ensureSearchHistoryView failed", e);
        }
    }

    private void renderSearchHistory() {
        mSearchHistoryFl.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(mSearchHistoryFl.getContext());
        for (int i = mSearchHistoryLists.size() - 1; i >= 0; i--) {
            TextView tag = (TextView) inflater.inflate(R.layout.search_history_tv, mSearchHistoryFl, false);
            tag.setText(mSearchHistoryLists.get(i));
            tag.setOnClickListener(view -> {
                if (mSearchInput != null) {
                    mSearchInput.setText(tag.getText());
                    mSearchInput.setSelection(tag.length());
                    mSearchListLayout.setVisibility(View.GONE);
                }
            });
            mSearchHistoryFl.addView(tag);
        }
    }

    @Override
    public void onViewInflated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewInflated(view, savedInstanceState);
        getActionBar().setTitle(com.sevtinge.hyperceiler.core.R.string.app_name);
        setExtraHorizontalPaddingEnable(true);
        mNestedHeaderLayout = view.findViewById(R.id.nestedheaderlayout);
        registerCoordinateScrollView(mNestedHeaderLayout);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mAnchorView = view.findViewById(R.id.header_view);
        HomePageBannerManager.setRefreshCallback(this::scheduleHeaderRefresh);
        mAnchorView.setOnClickListener(v -> {
            if (isClicking || mIsInActionMode) return;
            isClicking = true;
            ensureSearchHandler();
            if (mListView != null) {
                mListView.setVisibility(View.GONE);
            }
            startActionMode(mSearchCallback);
        });
        TextView textView = mAnchorView.findViewById(android.R.id.input);
        textView.setHint(com.sevtinge.hyperceiler.core.R.string.search);


        mNestedHeaderLayout = view.findViewById(R.id.nestedheaderlayout);
        Context context = getSafeContext();
        boolean effectEnabled = context != null && MiuiBlurUtils.isEffectEnable(context);
        mNestedHeaderLayout.setOverlayMode(effectEnabled);
        mNestedHeaderLayout.setEnableBlur(effectEnabled);
    }

    private void refreshHeader() {
        Context context = getSafeContext();
        if (context == null || mProxyAdapter == null || mListView == null) {
            return;
        }

        mListView.suppressLayout(true);
        try {
            HomePageHeaderHelper.refreshAll(context, mProxyAdapter, mBannerCallback);
        } finally {
            mListView.suppressLayout(false);
        }
    }

    private void scheduleHeaderRefresh() {
        mMainHandler.removeCallbacks(mRefreshHeaderTask);
        if (mListView != null) {
            mListView.removeCallbacks(mRefreshHeaderTask);
            mListView.post(mRefreshHeaderTask);
        } else {
            mMainHandler.post(mRefreshHeaderTask);
        }
    }

    @Override
    public void buildAdapter() {
        rebuildHomeAdapter(false);
    }

    private void rebuildHomeAdapter(boolean onlyIfChanged) {
        Context context = getSafeContext();
        if (context == null || mListView == null || mSearchResultListView == null) {
            return;
        }

        // 保持排序页的全量表，并在同一轮用最新状态生成展示列表和签名。
        buildHeaders();
        HeaderManager.HomeState state = HeaderManager.readHomeState(context, mHeaders);
        if (onlyIfChanged && Objects.equals(mLastHomeStateSignature, state.signature())) {
            return;
        }

        ProxyHeaderViewAdapter previousAdapter = getHeaderAdapter();
        if (previousAdapter != null) {
            previousAdapter.pause();
        }
        List<Header> displayHeaders = state.displayHeaders();
        mLastHomeStateSignature = state.signature();

        mHeaderAdapter = new HeaderAdapter(this, displayHeaders);
        mHeaderAdapter.setHasStableIds(true);
        mProxyAdapter = new ProxyHeaderViewAdapter(mHeaderAdapter);

        LinearLayoutManager manager = new LinearLayoutManager(context) {
            @Override
            public boolean canScrollVertically() {
                return mIsScrollEnableForListView && super.canScrollVertically();
            }
        };
        manager.setOrientation(LinearLayoutManager.VERTICAL);

        mListView.setLayoutManager(manager);
        mListView.setAdapter(mProxyAdapter);
        if (mListView.getItemDecorationCount() == 0) {
            CardItemDecoration decoration = new CardItemDecoration(getActivity());
            decoration.setCardMarginTop(context.getResources().getDimensionPixelSize(R.dimen.settings_banner_ly_padding_top_and_bottom));
            mListView.addItemDecoration(decoration);
        }
        mProxyAdapter.updateGroupInfo();

        // 预加载所有需要图标的 header，全部完成后再刷新列表
        List<String> packageNames = new ArrayList<>();
        for (Header h : displayHeaders) {
            if (h.fragment != null && !TextUtils.isEmpty(h.summary) && h.id != R.id.various) {
                packageNames.add(h.summary.toString());
            }
        }
        if (!packageNames.isEmpty()) {
            int headerIconSize = context.getResources().getDimensionPixelSize(R.dimen.header_icon_size);
            IconTitleLoader.preloadAll(context.getApplicationContext(), packageNames, headerIconSize, () ->
                runOnUiThreadIfAlive(() -> {
                    if (mHeaderAdapter != null) {
                    mHeaderAdapter.notifyDataSetChanged();
                    }
                })
            );
        }

        if (!mIsInActionMode) {
            mSearchResultListView.setVisibility(View.GONE);
            LinearLayoutManager layoutManager = new LinearLayoutManager(getActivity());
            layoutManager.setOrientation(LinearLayoutManager.VERTICAL);
            mSearchResultListView.setLayoutManager(layoutManager);
            mSearchResultListView.setAdapter(mSearchAdapter);
            if (mSearchResultListView.getItemDecorationCount() == 0) {
                mSearchResultListView.addItemDecoration(new CardItemDecoration(getActivity()));
            }
            mSearchAdapter.updateGroupInfo();
        } else if (!TextUtils.isEmpty(mSearchText)) {
            refreshSearchResult();
        }
        refreshHeader();
    }

    public void refreshSearchResult() {
        if (!TextUtils.isEmpty(mSearchText)) {
            ensureSearchHandler();
            mSearchHandler.removeMessages(1);
            mSearchHandler.obtainMessage(1, mSearchText).sendToTarget();
        }
    }

    public void ensureSearchHandler() {
        if (mSearchThread == null) {
            mSearchThread = new HandlerThread("SettingsFragment-Search");
            mSearchThread.start();
            mSearchHandler = new SearchHandler(mSearchThread.getLooper());
        }
    }


    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.home_menu, menu);
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.function_setting) {
            IntentUtils.goToCustomOrderDialog(requireActivity(), this);
        } else if (itemId == R.id.quick_restart) {
            DialogHelper.showRestartDialog(requireContext());
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void refresh() {
        buildAdapter();
    }

    @Override
    public void onDismiss() {

    }

    private class SearchHandler extends Handler {
        public SearchHandler(@NonNull Looper looper) {
            super(looper);
        }

        private boolean isCurrentQuery(String query) {
            return this == mSearchHandler && mIsInActionMode && isFragmentUiAvailable()
                && Objects.equals(query, mSearchText);
        }

        @Override
        public void handleMessage(@NonNull Message msg) {
            try {
                if (msg.what == 1) {
                    String query = (String) msg.obj;
                    Context context = getSafeContext();
                    if (mIsInActionMode && context != null) {
                        mMainHandler.post(() -> {
                            if (isCurrentQuery(query) && mSearchLoadingView != null) {
                                mSearchLoadingView.setVisibility(View.VISIBLE);
                            }
                        });
                        SearchHelper.SearchResult results = SearchHelper.search(context, query);

                        mMainHandler.post(() -> {
                            if (isCurrentQuery(query) && mSearchAdapter != null
                                && mSearchLoadingView != null && mListView != null) {
                                mSearchAdapter.refresh(results, query);
                                mSearchLoadingView.setVisibility(View.GONE);
                                mListView.setVisibility(View.GONE);
                                setSearchHistoryVisiable(TextUtils.isEmpty(query) && hasSearchHistory());
                            }
                        });
                    }
                }
            } catch (Exception e) {
                AndroidLog.e(TAG, "SearchHandler handleMessage failed", e);
            }

        }
    }

    @Override
    public void onContentInsetChanged(Rect rect) {
        super.onContentInsetChanged(rect);
        if (mListView != null) {
            ViewUtils.RelativePadding relativePadding = new ViewUtils.RelativePadding(mListView);
            boolean isLayoutRtl = ViewUtils.isLayoutRtl(mListView);
            relativePadding.start += isLayoutRtl ? rect.right : rect.left;
            relativePadding.end += isLayoutRtl ? rect.left : rect.right;
            relativePadding.bottom = rect.top;
            relativePadding.applyToView(mListView);
        }
        mSearchResultLinearLayout.setPadding(
            mSearchResultLinearLayout.getPaddingLeft(),
            rect.top,
            mSearchResultLinearLayout.getPaddingRight(),
            mSearchResultLinearLayout.getPaddingBottom()
        );
    }

    @Override
    public void onExtraPaddingChanged(int extraHorizontalPadding) {
        super.onExtraPaddingChanged(extraHorizontalPadding);
        int margin = (int) (extraHorizontalPadding + (ContainerToken.PADDING_BASE_DP * 3 * getResources().getDisplayMetrics().density));
        setExtraPadding(mListView, margin);
        setExtraPadding(mSearchResultListView, margin);
        if (mAnchorView != null) {
            FrameLayout frameLayout = mAnchorView.findViewById(fan.appcompat.R.id.search_mode_stub);
            if (frameLayout != null) {
                frameLayout.setPaddingRelative(margin, frameLayout.getPaddingTop(), margin, frameLayout.getPaddingBottom());
            }
        }
        if (mSearchListLayout != null) {
            mSearchListLayout.setPaddingRelative(margin, mSearchListLayout.getPaddingTop(), margin, mSearchListLayout.getPaddingBottom());
        }
    }

    private void setExtraPadding(RecyclerView recyclerView, int margin) {
        if (recyclerView == null || recyclerView.getItemDecorationCount() == 0) {
            return;
        }
        RecyclerView.ItemDecoration itemDecoration = recyclerView.getItemDecorationAt(0);
        if (itemDecoration instanceof CardItemDecoration cardItemDecoration) {
            cardItemDecoration.setCardMarginStart(margin);
            cardItemDecoration.setCardMarginEnd(margin);
            if (recyclerView.getAdapter() != null) {
                recyclerView.getAdapter().notifyDataSetChanged();
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mSearchHistoryLists = null;
        mSearchHistoryFl = null;
        mSearchListLayout = null;
        HomePageBannerManager.setRefreshCallback(null);
        mMainHandler.removeCallbacks(mRefreshHeaderTask);
        if (mListView != null) {
            mListView.removeCallbacks(mRefreshHeaderTask);
        }
        if (mSearchHandler != null) {
            mSearchHandler.removeCallbacksAndMessages(null);
        }
        if (mSearchThread != null) {
            mSearchThread.quitSafely();
            mSearchThread = null;
            mSearchHandler = null;
        }
    }

}
