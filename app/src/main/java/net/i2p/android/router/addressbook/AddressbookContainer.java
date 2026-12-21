package net.i2p.android.router.addressbook;

import android.app.Activity;
import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
//import android.support.v4.app.Fragment;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
//import android.support.v4.app.FragmentManager;
import androidx.fragment.app.FragmentManager;
//import android.support.v4.app.FragmentPagerAdapter;
import androidx.fragment.app.FragmentPagerAdapter;
//import android.support.v4.app.FragmentTransaction;
import androidx.fragment.app.FragmentTransaction;
//import android.support.v4.view.MenuItemCompat;
import androidx.core.view.MenuItemCompat;
//import android.support.v4.view.ViewPager;
import androidx.viewpager.widget.ViewPager;
//import android.support.v7.widget.SearchView;
import androidx.appcompat.widget.SearchView;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import net.lucode.hackware.magicindicator.MagicIndicator;
import net.lucode.hackware.magicindicator.ViewPagerHelper;
import net.lucode.hackware.magicindicator.buildins.commonnavigator.CommonNavigator;

import net.i2p.android.router.R;
import net.i2p.android.router.util.NamingServiceUtil;
import net.i2p.android.router.util.Util;
import net.i2p.client.naming.NamingService;
import net.lucode.hackware.magicindicator.buildins.commonnavigator.abs.CommonNavigatorAdapter;
import net.lucode.hackware.magicindicator.buildins.commonnavigator.abs.IPagerIndicator;
import net.lucode.hackware.magicindicator.buildins.commonnavigator.abs.IPagerTitleView;
import net.lucode.hackware.magicindicator.buildins.commonnavigator.indicators.LinePagerIndicator;
import net.lucode.hackware.magicindicator.buildins.commonnavigator.titles.ColorTransitionPagerTitleView;
import net.lucode.hackware.magicindicator.buildins.commonnavigator.titles.SimplePagerTitleView;

public class AddressbookContainer extends Fragment
        implements AddressbookFragment.OnAddressSelectedListener,
        SearchView.OnQueryTextListener {
    public static final int ADD_WIZARD_REQUEST = 1;
    public static final String ADD_WIZARD_DATA = "add_wizard_data";
    private MagicIndicator mPageIndicator;
    private final android.os.Handler search = new android.os.Handler(android.os.Looper.getMainLooper());
    private String query = "";
    private final Runnable applyQuery = () -> filterAddresses(query);

    /**
     * Whether or not the container is in two-pane mode, i.e. running on a tablet
     * device.
     */
    private boolean mTwoPane;

    ViewPager mViewPager;
    FragmentPagerAdapter mFragPagerAdapter;
    private static final String FRAGMENT_ROUTER = "router_fragment";
    private static final String FRAGMENT_PRIVATE = "private_fragment";
    private static final int FRAGMENT_ID_ROUTER = 0;
    private static final int FRAGMENT_ID_PRIVATE = 1;
    AddressbookFragment mRouterFrag;
    AddressbookFragment mPrivateFrag;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.container_addressbook, container, false);

        if (v.findViewById(R.id.right_fragment) != null) {
            // The detail container view will be present only in the
            // large-screen layouts (res/values-large and
            // res/values-sw600dp). If this view is present, then the
            // activity should be in two-pane mode.
            mTwoPane = true;
        }
    
        if (!mTwoPane) {
            // Initialize ViewPager and adapter first
            mViewPager = (ViewPager) v.findViewById(R.id.pager);
            mFragPagerAdapter = new AddressbookPagerAdapter(getActivity(), getChildFragmentManager());
            mViewPager.setAdapter(mFragPagerAdapter);
            
            // Then set up MagicIndicator
            mPageIndicator = v.findViewById(R.id.magic_indicator);
            setupMagicIndicator();
            mViewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
                @Override
                public void onPageSelected(int position) {
                    applyNow();
                }
            });
        }

        if (savedInstanceState != null) {
            mRouterFrag = (AddressbookFragment) getChildFragmentManager().getFragment(
                    savedInstanceState, FRAGMENT_ROUTER);
            mPrivateFrag = (AddressbookFragment) getChildFragmentManager().getFragment(
                    savedInstanceState, FRAGMENT_PRIVATE);
        } else if (mTwoPane) {
            // TODO if these were instantiated in the background, wouldn't savedInstanceState != null?
            mRouterFrag = (AddressbookFragment) getChildFragmentManager().findFragmentById(R.id.left_fragment);
            mPrivateFrag = (AddressbookFragment) getChildFragmentManager().findFragmentById(R.id.right_fragment);

            // Set up the two pages
            FragmentTransaction ft = getChildFragmentManager().beginTransaction();
            if (mRouterFrag == null) {
                mRouterFrag = AddressbookFragment.newInstance(AddressbookFragment.ROUTER_BOOK);
                ft.add(R.id.left_fragment, mRouterFrag);
            }
            if (mPrivateFrag == null) {
                mPrivateFrag = AddressbookFragment.newInstance(AddressbookFragment.PRIVATE_BOOK);
                ft.add(R.id.right_fragment, mPrivateFrag);
            }
            ft.commit();
        }

        return v;
    }

    @Override
    public void onViewStateRestored(Bundle state) {
        super.onViewStateRestored(state);
        // Restoring page zero does not necessarily trigger onPageSelected.
        // Wait until the pager has attached its retained child views.
        search.removeCallbacks(applyQuery);
        search.post(applyQuery);
    }

    public class AddressbookPagerAdapter extends FragmentPagerAdapter {
        private static final int NUM_ITEMS = 2;

        private Context mContext;

        public AddressbookPagerAdapter(Context context, FragmentManager fm) {
            super(fm);
            mContext = context;
        }

        @Override
        public int getCount() {
            return NUM_ITEMS;
        }

        @Override
        public Fragment getItem(int position) {
            switch (position) {
                case FRAGMENT_ID_ROUTER:
                    return (mRouterFrag = AddressbookFragment.newInstance(AddressbookFragment.ROUTER_BOOK));
                case FRAGMENT_ID_PRIVATE:
                    return (mPrivateFrag = AddressbookFragment.newInstance(AddressbookFragment.PRIVATE_BOOK));
                default:
                    return null;
            }
        }

        @Override
        public CharSequence getPageTitle(int position) {
            switch (position) {
                case FRAGMENT_ID_ROUTER:
                    return mContext.getString(R.string.label_router);
                case FRAGMENT_ID_PRIVATE:
                    return mContext.getString(R.string.label_private);
                default:
                    return null;
            }
        }
    }

    @Override
    public void onCreateOptionsMenu(Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.container_addressbook_actions, menu);
        Activity activity = getActivity();
        if (activity != null) {
            SearchManager searchManager = (SearchManager) activity.getSystemService(Context.SEARCH_SERVICE);
            MenuItem searchItem = menu.findItem(R.id.action_search_addressbook);
            SearchView searchView = (SearchView) MenuItemCompat.getActionView(searchItem);
            searchView.setSearchableInfo(searchManager.getSearchableInfo(activity.getComponentName()));
            searchView.setOnQueryTextListener(this);
        }
    }

    @Override
    public void setMenuVisibility(boolean menuVisible) {
        super.setMenuVisibility(menuVisible);

        setChildMenuVisibility(mRouterFrag, FRAGMENT_ID_ROUTER, menuVisible);
        setChildMenuVisibility(mPrivateFrag, FRAGMENT_ID_PRIVATE, menuVisible);
    }

    private void setChildMenuVisibility(Fragment fragment, int itemNumber, boolean menuVisible) {
        if (fragment != null) {
            if (mViewPager != null)
                menuVisible = menuVisible && mViewPager.getCurrentItem() == itemNumber;
            fragment.setMenuVisibility(menuVisible);
        }
    }

    @Override
    public void setUserVisibleHint(boolean isVisibleToUser) {
        super.setUserVisibleHint(isVisibleToUser);

        setChildUserVisibleHint(mRouterFrag, FRAGMENT_ID_ROUTER, isVisibleToUser);
        setChildUserVisibleHint(mPrivateFrag, FRAGMENT_ID_PRIVATE, isVisibleToUser);
    }

    private void setChildUserVisibleHint(Fragment fragment, int itemNumber, boolean isVisibleToUser) {
        if (fragment != null) {
            if (mViewPager != null)
                isVisibleToUser = isVisibleToUser && mViewPager.getCurrentItem() == itemNumber;
            fragment.setUserVisibleHint(isVisibleToUser);
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);

        // Since the pager fragments don't have known tags or IDs, the only way to persist the
        // reference is to use putFragment/getFragment. Remember, we're not persisting the exact
        // Fragment instance. This mechanism simply gives us a way to persist access to the
        // 'current' fragment instance for the given fragment (which changes across orientation
        // changes).
        //
        // The outcome of all this is that the "Refresh" menu button refreshes the stream across
        // orientation changes.
        if (mRouterFrag != null)
            getChildFragmentManager().putFragment(outState, FRAGMENT_ROUTER, mRouterFrag);
        if (mPrivateFrag != null)
            getChildFragmentManager().putFragment(outState, FRAGMENT_PRIVATE, mPrivateFrag);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == ADD_WIZARD_REQUEST &&
                resultCode == Activity.RESULT_OK) {
            // Save the new entry
            Bundle entryData = data.getExtras().getBundle(ADD_WIZARD_DATA);
            NamingService ns = NamingServiceUtil.getNamingService(Util.getRouterContext(),
                    AddressbookFragment.PRIVATE_BOOK);
            NamingServiceUtil.addFromWizard(getActivity(), ns, entryData, false);
            // The loader will be notified by the NamingService
        }
    }

    // AddressbookFragment.OnAddressSelectedListener

    public void onAddressSelected(CharSequence host) {
        if (Intent.ACTION_PICK.equals(getActivity().getIntent().getAction())) {
            Intent result = new Intent();
            result.setData(Uri.parse("http://" + host));
            getActivity().setResult(Activity.RESULT_OK, result);
            getActivity().finish();
        } else {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setData(Uri.parse("http://" + host));
            startActivity(i);
        }
    }

    // SearchView.OnQueryTextListener

    public boolean onQueryTextChange(String newText) {
        query = newText;
        search.removeCallbacks(applyQuery);
        if (query.isEmpty())
            applyNow();
        else
            search.postDelayed(applyQuery, 250);
        return true;
    }

    public boolean onQueryTextSubmit(String text) {
        query = text;
        applyNow();
        return true;
    }

    private void applyNow() {
        search.removeCallbacks(applyQuery);
        filterAddresses(query);
    }

    @Override
    public void onDestroyView() {
        search.removeCallbacks(applyQuery);
        mViewPager = null;
        super.onDestroyView();
    }

    private void filterAddresses(String query) {
        if (getView() == null)
            return;
        int page = mViewPager == null ? -1 : mViewPager.getCurrentItem();
        if (mRouterFrag != null && (mTwoPane || page == FRAGMENT_ID_ROUTER))
            mRouterFrag.filterAddresses(query);
        if (mPrivateFrag != null && (mTwoPane || page == FRAGMENT_ID_PRIVATE))
            mPrivateFrag.filterAddresses(query);
    }

    private void setupMagicIndicator() {
        if (mPageIndicator == null || mFragPagerAdapter == null || mViewPager == null) {
            return;
        }
    
        CommonNavigator commonNavigator = new CommonNavigator(getContext());
        commonNavigator.setAdapter(new CommonNavigatorAdapter() {
            @Override
            public int getCount() {
                return mFragPagerAdapter.getCount();
            }
    
            @Override
            public IPagerTitleView getTitleView(Context context, int index) {
                SimplePagerTitleView titleView = new ColorTransitionPagerTitleView(context);
                titleView.setText(mFragPagerAdapter.getPageTitle(index));
                titleView.setNormalColor(ContextCompat.getColor(context, R.color.primary_text_disabled_material_dark));
                titleView.setSelectedColor(ContextCompat.getColor(context, R.color.primary_text_default_material_dark));
                titleView.setOnClickListener(v -> mViewPager.setCurrentItem(index));
                return titleView;
            }
    
            @Override
            public IPagerIndicator getIndicator(Context context) {
                LinePagerIndicator indicator = new LinePagerIndicator(context);
                indicator.setColors(ContextCompat.getColor(context, R.color.primary));
                return indicator;
            }
        });
    
        mPageIndicator.setNavigator(commonNavigator);
        ViewPagerHelper.bind(mPageIndicator, mViewPager);
    }
}
