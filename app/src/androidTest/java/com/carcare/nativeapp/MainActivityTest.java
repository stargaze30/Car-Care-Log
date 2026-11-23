package com.carcare.nativeapp;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.carcare.nativeapp.data.CarDatabase;
import com.carcare.nativeapp.data.CarRepository;
import com.carcare.nativeapp.data.entity.Entry;
import com.carcare.nativeapp.ui.MainActivity;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** 실제 화면을 눌러 보는 테스트. 메모리 DB를 쓰므로 휴대폰에서 실행해도 기록이 바뀌지 않습니다. */
@RunWith(AndroidJUnit4.class)
public class MainActivityTest {
    private Context context;
    private CarRepository repo;

    @Before
    public void useMemoryDatabase() {
        context = ApplicationProvider.getApplicationContext();
        repo = new CarRepository(CarDatabase.inMemory(context));
        CarCareApp.from(context).useRepositoryForTest(repo);
    }

    @Test
    public void appHasNoInternetPermission() throws Exception {
        PackageInfo info = context.getPackageManager()
                .getPackageInfo(context.getPackageName(), PackageManager.GET_PERMISSIONS);
        assertTrue(info.requestedPermissions == null
                || !Arrays.asList(info.requestedPermissions).contains("android.permission.INTERNET"));
    }

    @Test
    public void launchesStraightToHome_andTabsSwitch() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            waitUntilLoaded();
            onView(withText("오늘도, 좋은 드라이브.")).check(matches(isDisplayed()));
            onView(withId(R.id.tab_history)).perform(click());
            onView(withText("기록 모아보기")).check(matches(isDisplayed()));
            onView(withId(R.id.tab_care)).perform(click());
            onView(withText("소모품과 정비")).check(matches(isDisplayed()));
            onView(withId(R.id.tab_stats)).perform(click());
            onView(withText("내 차의 통계")).check(matches(isDisplayed()));
            onView(withId(R.id.tab_settings)).perform(click());
            onView(withText("내 차에 맞게, 내 방식대로")).check(matches(isDisplayed()));
        }
    }

    @Test
    public void fuelRecord_savesWithBlankLocation_andZeroLitersKeepsFormOpen() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            waitUntilLoaded();

            onView(withId(R.id.addFuel)).perform(scrollTo(), click());
            onView(withId(R.id.liters)).inRoot(isDialog()).perform(scrollTo(), replaceText("40"));
            onView(withId(R.id.cost)).inRoot(isDialog()).perform(scrollTo(), replaceText("80000"));
            onView(withText("저장")).inRoot(isDialog()).perform(click());

            List<Entry> entries = waitForEntries(1);
            Entry saved = entries.get(0);
            assertEquals(40, saved.liters, 0);
            assertTrue(saved.place.isEmpty() && saved.address.isEmpty());

            onView(withId(R.id.addFuel)).perform(scrollTo(), click());
            onView(withId(R.id.liters)).inRoot(isDialog()).perform(scrollTo(), replaceText("0"));
            onView(withId(R.id.cost)).inRoot(isDialog()).perform(scrollTo(), replaceText("100"));
            onView(withText("저장")).inRoot(isDialog()).perform(click());
            onView(withId(R.id.formError)).inRoot(isDialog()).check(matches(withText(containsString("주유량"))));
            assertEquals(1, repo.snapshot().entries.size());
        }
    }

    /** 첫 화면이 DB를 다 읽을 때까지(차량 이름이 버튼에 나올 때까지) 기다립니다. */
    private void waitUntilLoaded() {
        long deadline = System.currentTimeMillis() + 10_000;
        AssertionError last = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(withId(R.id.vehiclePicker)).check(matches(withText(containsString("M340i"))));
                return;
            } catch (AssertionError e) {
                last = e;
                sleep();
            }
        }
        throw last;
    }

    private List<Entry> waitForEntries(int count) {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            List<Entry> entries = repo.snapshot().entries;
            if (entries.size() == count) return entries;
            sleep();
        }
        assertFalse("기록이 " + count + "개가 되지 않았습니다.", true);
        return null;
    }

    private static void sleep() {
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
