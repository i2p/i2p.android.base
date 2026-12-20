package net.i2p.android;

import android.content.Context;
import net.i2p.android.router.service.AndroidSAMSecureSession;
import java.util.Properties;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import android.os.Bundle;
import androidx.test.core.app.ActivityScenario;
import com.androidplot.xy.XYPlot;
import net.i2p.android.router.addressbook.AddressbookAddWizardModel;
import net.i2p.android.router.stats.RateGraphFragment;
import net.i2p.android.router.util.NamingServiceUtil;
import org.junit.After;
import static org.junit.Assert.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import net.i2p.android.router.R;
import net.i2p.android.wizard.model.I2PDestinationPage;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.swipeLeft;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.hasSibling;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.platform.app.InstrumentationRegistry.getInstrumentation;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;

@RunWith(AndroidJUnit4.class)
public class I2PActivityTest {

    private ActivityScenario<I2PActivity> scenario;

    @Before
    public void setUp() {
        Context context = getInstrumentation().getTargetContext();
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putString(context.getString(R.string.PREF_LANGUAGE), "en").commit();
        context.getSharedPreferences("net.i2p.android.router", Context.MODE_PRIVATE).edit()
                .putBoolean("app.dialog.configureBrowser", false)
                .putBoolean("app.dialog.configureBattery", false).commit();
        scenario = ActivityScenario.launch(I2PActivity.class);
    }

    @After
    public void closeActivity() {
        if (scenario != null)
            scenario.close();
    }

    @Test
    public void samRequiresFreshConsentEvenForTheSameName() throws Exception {
        AndroidSAMSecureSession session = new AndroidSAMSecureSession(getInstrumentation().getTargetContext());
        Properties props = new Properties();
        props.setProperty("USER", "test client");
        for (boolean allow : new boolean[]{true, false}) {
            FutureTask<Boolean> result = new FutureTask<>(() ->
                    session.approveOrDenySecureSession(new Properties(), props));
            new Thread(result).start();
            try {
                onView(withText(R.string.sam_request))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .check(matches(isDisplayed()));
                if (allow)
                    scenario.recreate();
                onView(withText(allow ? R.string.sam_allow_once : R.string.sam_deny))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click());
                assertEquals(allow, result.get(5, TimeUnit.SECONDS));
            } finally {
                result.cancel(true);
            }
            getInstrumentation().waitForIdleSync();
        }
    }

    @Test
    public void aboutPreservesBothProjectSchemes() {
        scenario.onActivity(activity -> {
            net.i2p.android.router.dialog.AboutDialog about =
                    new net.i2p.android.router.dialog.AboutDialog();
            about.showNow(activity.getSupportFragmentManager(), "about");
            android.widget.TextView project = about.requireDialog().findViewById(R.id.url_project);
            android.text.style.URLSpan[] links = project.getUrls();
            assertEquals(2, links.length);
            assertEquals("https://geti2p.net", links[0].getURL());
            assertEquals("http://i2p-projekt.i2p", links[1].getURL());
            about.dismissNow();
        });
    }

    @Test
    public void graphSurvivesRecreation() {
        scenario.onActivity(activity -> {
            RateGraphFragment fragment = RateGraphFragment.newInstance("bw.sendRate", 60000);
            activity.getSupportFragmentManager().beginTransaction()
                    .add(android.R.id.content, fragment, "plot").commitNow();
            assertTrue(fragment.requireView() instanceof XYPlot);
        });
        scenario.recreate();
        scenario.onActivity(activity -> assertTrue(activity.getSupportFragmentManager()
                .findFragmentByTag("plot").requireView() instanceof XYPlot));
    }

    @Test
    public void incompleteAddressWizard() {
        scenario.onActivity(activity -> {
            AddressbookAddWizardModel model = new AddressbookAddWizardModel(activity);
            Bundle state = new Bundle();
            state.putBundle("obsolete page", new Bundle());
            state.putBundle(activity.getString(R.string.addressbook_add_wizard_k_name), null);
            model.load(null);
            model.load(state);
            assertNotNull(model.findByKey(activity.getString(R.string.addressbook_add_wizard_k_destination)));
            assertFalse(((I2PDestinationPage) model.getCurrentPageSequence().get(1)).isValid());
            NamingServiceUtil.addFromWizard(activity, "privatehosts.txt", null);
            NamingServiceUtil.addFromWizard(activity, "privatehosts.txt", model.save());
        });
    }

    @Test
    public void testMainTabs() {
        // The router normally unlocks the pager after startup. Keep UI tests offline.
        scenario.onActivity(activity -> activity.mViewPager.setPagingEnabled(true));
        onView(withId(R.id.router_onoff_button)).check(matches(isDisplayed()));

        // Press "Tunnels" tab
        onView(allOf(withText(R.string.label_tunnels),
                not(isDescendantOfA(withId(R.id.main_scrollview))))).perform(click());
        onView(withId(R.id.router_onoff_button)).check(matches(not(isDisplayed())));
        onView(withText(R.string.label_i2ptunnel_client)).check(matches(isDisplayed()));

        // Press "Addresses" tab
        onView(withText(R.string.label_addresses)).perform(click());
        onView(withText(R.string.label_i2ptunnel_client)).check(matches(not(isDisplayed())));
        onView(withText(R.string.label_router)).check(matches(isDisplayed()));

        // Press "Console" tab
        onView(withText(R.string.label_console)).perform(click());
        // Addressbook fragment should have been destroyed
        onView(withText(R.string.label_router)).check(doesNotExist());
        onView(withId(R.id.router_onoff_button)).check(matches(isDisplayed()));
    }

    @Test
    public void testMainSwipe() {
        // The router normally unlocks the pager after startup. Keep UI tests offline.
        scenario.onActivity(activity -> activity.mViewPager.setPagingEnabled(true));
        onView(withId(R.id.router_onoff_button)).check(matches(isDisplayed()));

        onView(allOf(withId(R.id.pager), withParent(hasSibling(withId(R.id.main_toolbar))))).perform(swipeLeft());
        onView(withId(R.id.router_onoff_button)).check(matches(not(isDisplayed())));
        onView(withText(R.string.label_i2ptunnel_client)).check(matches(isDisplayed()));

        onView(allOf(withId(R.id.pager), withParent(hasSibling(withId(R.id.main_toolbar))))).perform(swipeLeft());
        // TODO: test tunnels ViewPager
        onView(allOf(withId(R.id.pager), withParent(hasSibling(withId(R.id.main_toolbar))))).perform(swipeLeft());
        onView(withText(R.string.label_i2ptunnel_client)).check(matches(not(isDisplayed())));
        onView(withText(R.string.label_router)).check(matches(isDisplayed()));
        // TODO: test addressbook ViewPager
    }

    @Test
    public void testSettingsNavigation() {
        // Open settings menu
        openActionBarOverflowOrOptionsMenu(getInstrumentation().getTargetContext());
        onView(withText(R.string.menu_settings)).perform(click());

        // Open bandwidth page
        onView(withText(R.string.settings_label_bandwidth_net)).perform(click());
        onView(withText(R.string.settings_label_startOnBoot)).check(matches(isDisplayed()));
        pressBack();

        // Open graphs page
        onView(withText(R.string.label_graphs)).perform(click());
        onView(withText(R.string.router_not_running)).check(matches(isDisplayed()));
        pressBack();

        // Open logging page
        onView(withText(R.string.settings_label_logging)).perform(click());
        onView(withText(R.string.settings_label_default_log_level)).check(matches(isDisplayed()));
        pressBack();

        // Open addressbook page
        onView(withText(R.string.label_addressbook)).perform(click());
        onView(withText("Subscriptions")).check(matches(isDisplayed()));
        closeSoftKeyboard();
        pressBack();

        // Back can dismiss the IME while the subscriptions editor still owns focus.
        try {
            onView(withId(R.id.subscriptions_content)).check(matches(isDisplayed()));
            pressBack();
        } catch (androidx.test.espresso.NoMatchingViewException alreadyClosed) {
            // No IME was showing and the activity already closed.
        }

        // Open advanced settings
        onView(withText(R.string.settings_label_advanced)).perform(click());
        onView(withText(R.string.settings_label_transports)).check(matches(isDisplayed()));
        pressBack();

        // Check back exits settings
        onView(withText(R.string.settings_label_advanced)).check(matches(isDisplayed()));
        pressBack();
        onView(withText(R.string.settings_label_advanced)).check(doesNotExist());
    }
}