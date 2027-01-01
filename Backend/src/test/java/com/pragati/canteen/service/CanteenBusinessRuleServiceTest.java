package com.pragati.canteen.service;

import com.pragati.canteen.entity.FoodCategory;
import com.pragati.canteen.entity.FoodItem;
import com.pragati.canteen.enums.MealType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CanteenBusinessRuleServiceTest {

    private CanteenBusinessRuleService businessRuleService;

    @BeforeEach
    void setUp() {
        businessRuleService = new CanteenBusinessRuleService();
    }

    @Test
    @DisplayName("Morning Tiffins window: Open between 6:00 AM and 9:30 AM")
    void testMorningTiffinsWindow() {
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(5, 59))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(6, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(8, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(9, 30))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(9, 31))).isFalse();
    }

    @Test
    @DisplayName("Lunch Pre-Orders window: Open between 9:00 AM and 12:00 PM")
    void testLunchPreOrdersWindow() {
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(8, 59))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(9, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(11, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(12, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(12, 1))).isFalse();
    }

    @Test
    @DisplayName("Evening Snacks window: Open between 1:00 PM and 3:30 PM (13:00 - 15:30)")
    void testEveningSnacksWindow() {
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(12, 59))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(13, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(14, 30))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(15, 30))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(15, 31))).isFalse();
    }

    @Test
    @DisplayName("Cakes window: Must book before 1:00 PM (13:00)")
    void testCakesBookingWindow() {
        assertThat(businessRuleService.isWindowOpen(MealType.CAKE, LocalTime.of(8, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.CAKE, LocalTime.of(12, 59))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.CAKE, LocalTime.of(13, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.CAKE, LocalTime.of(13, 1))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.CAKE, LocalTime.of(16, 0))).isFalse();
    }

    @Test
    @DisplayName("All-Day items are always open throughout the day")
    void testAllDayItemsWindow() {
        assertThat(businessRuleService.isWindowOpen(MealType.ALL_DAY, LocalTime.of(2, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.ALL_DAY, LocalTime.of(14, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.ALL_DAY, LocalTime.of(23, 59))).isTrue();
    }

    @Test
    @DisplayName("Verify user-friendly schedule messages")
    void testScheduleMessages() {
        String tiffinMsg = businessRuleService.getScheduleMessage(MealType.BREAKFAST, LocalTime.of(7, 30));
        assertThat(tiffinMsg).contains("Window OPEN: Morning Tiffins");

        String tiffinClosed = businessRuleService.getScheduleMessage(MealType.BREAKFAST, LocalTime.of(11, 0));
        assertThat(tiffinClosed).contains("Window CLOSED: Morning Tiffins");

        String cakeMsg = businessRuleService.getScheduleMessage(MealType.CAKE, LocalTime.of(10, 0));
        assertThat(cakeMsg).contains("pickup after 3:00 PM");
    }

    @Test
    @DisplayName("Time-of-day matrix (9:00 AM, 12:00 PM, 12:30 PM, 2:00 PM, 4:00 PM, 8:00 PM): Packaged Snacks, Biscuits & Ice Creams remain open all day")
    void testAllDayCategoriesAndWindowMatrixAcrossSchedule() {
        FoodCategory packagedSnacks = FoodCategory.builder().id(7L).categoryName("Packaged Snacks").active(true).build();
        FoodCategory biscuits = FoodCategory.builder().id(8L).categoryName("Biscuits").active(true).build();
        FoodCategory iceCreams = FoodCategory.builder().id(6L).categoryName("Ice Creams").active(true).build();

        // Even if an admin item or DTO omitted mealType or was saved with LUNCH, all-day categories must remain ALL_DAY
        FoodItem lays = FoodItem.builder()
                .id(15L)
                .foodName("Lays Classic Salted Chips")
                .category(packagedSnacks)
                .mealType(MealType.LUNCH)
                .active(true)
                .availableToday(true)
                .availableStock(50)
                .build();
        FoodItem cookies = FoodItem.builder()
                .id(14L)
                .foodName("Butter Cookies")
                .category(biscuits)
                .mealType(null)
                .active(true)
                .availableToday(true)
                .availableStock(40)
                .build();
        FoodItem iceCream = FoodItem.builder()
                .id(12L)
                .foodName("Vanilla Cup")
                .category(iceCreams)
                .mealType(MealType.ALL_DAY)
                .active(true)
                .availableToday(true)
                .availableStock(30)
                .build();

        assertThat(businessRuleService.resolveEffectiveMealType(lays)).isEqualTo(MealType.ALL_DAY);
        assertThat(businessRuleService.resolveEffectiveMealType(cookies)).isEqualTo(MealType.ALL_DAY);
        assertThat(businessRuleService.resolveEffectiveMealType(iceCream)).isEqualTo(MealType.ALL_DAY);

        List<LocalTime> requiredCheckTimes = List.of(
                LocalTime.of(9, 0),   // 9:00 AM
                LocalTime.of(12, 0),  // 12:00 PM
                LocalTime.of(12, 30), // 12:30 PM
                LocalTime.of(14, 0),  // 2:00 PM
                LocalTime.of(16, 0),  // 4:00 PM
                LocalTime.of(20, 0)   // 8:00 PM
        );

        for (LocalTime t : requiredCheckTimes) {
            assertThat(businessRuleService.isWindowOpen(lays, t)).isTrue();
            assertThat(businessRuleService.isWindowOpen(cookies, t)).isTrue();
            assertThat(businessRuleService.isWindowOpen(iceCream, t)).isTrue();
            assertThat(businessRuleService.getScheduleMessage(lays, t)).doesNotContain("Lunch");
        }

        // Verify restricted categories at each exact test time:
        // 9:00 AM: Breakfast open, Lunch open, Evening Snacks closed
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(9, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(9, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(9, 0))).isFalse();

        // 12:00 PM: Breakfast closed, Lunch cutoff boundary, Evening Snacks closed
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(12, 0))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(12, 0))).isTrue();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(12, 0))).isFalse();

        // 12:30 PM: Breakfast closed, Lunch closed, Evening Snacks closed
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(12, 30))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(12, 30))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(12, 30))).isFalse();

        // 2:00 PM: Breakfast closed, Lunch closed, Evening Snacks open
        assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, LocalTime.of(14, 0))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, LocalTime.of(14, 0))).isFalse();
        assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, LocalTime.of(14, 0))).isTrue();

        // 4:00 PM & 8:00 PM: All time-restricted categories closed; All-Day remains open
        for (LocalTime evening : List.of(LocalTime.of(16, 0), LocalTime.of(20, 0))) {
            assertThat(businessRuleService.isWindowOpen(MealType.BREAKFAST, evening)).isFalse();
            assertThat(businessRuleService.isWindowOpen(MealType.LUNCH, evening)).isFalse();
            assertThat(businessRuleService.isWindowOpen(MealType.SNACKS, evening)).isFalse();
            assertThat(businessRuleService.isWindowOpen(MealType.CAKE, evening)).isFalse();
        }
    }
}

