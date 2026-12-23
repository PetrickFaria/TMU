package io.github.petrickfaria.tmu;

import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.eventbus.api.bus.BusGroup;

final class TmuTestRegistration {
    private TmuTestRegistration() {}

    static void register(BusGroup bus) {
        var tests = DeferredRegister.create(Registries.TEST_FUNCTION, Tmu.ID);
        register(tests, "arcane_textures_cover_every_model_face", TmuArcaneGameTests::arcaneTexturesCoverEveryModelFace);
        register(tests, "exact_golem_charge_and_committed_state", TmuArcaneGameTests::exactGolemChargeAndCommittedState);
        register(tests, "wounded_legacy_arcane_keeps_its_health_percentage", TmuArcaneGameTests::woundedLegacyArcaneKeepsItsHealthPercentage);
        register(tests, "radius_uses_the_physical_center", TmuArcaneGameTests::radiusUsesThePhysicalCenter);
        register(tests, "magical_strike_plays_once_and_leaves_the_world_intact", TmuArcaneGameTests::magicalStrikePlaysOnceAndLeavesTheWorldIntact);
        register(tests, "nearby_balances_are_isolated_and_spend_per_golem", TmuArcaneGameTests::nearbyBalancesAreIsolatedAndSpendPerGolem);
        register(tests, "failed_and_reentrant_insertion_cannot_double_spend", TmuArcaneGameTests::failedAndReentrantInsertionCannotDoubleSpend);
        register(tests, "only_manual_pumpkin_placement_identifies_the_creator", TmuArcaneGameTests::onlyManualPumpkinPlacementIdentifiesTheCreator);
        register(tests, "crystal_bands_do_not_jump_at_thresholds", TmuBalanceGameTests::crystalBandsDoNotJumpAtThresholds);
        register(tests, "whole_tmu_returns", TmuBalanceGameTests::wholeTmuReturns);
        register(tests, "whole_balance_survives_split_stacks_and_reload", TmuBalanceGameTests::wholeBalanceSurvivesSplitStacksAndReload);
        register(tests, "crystal_motion_and_balance_message", TmuBalanceGameTests::crystalMotionAndBalanceMessage);
        register(tests, "paid_deposits_keep_items_locked", TmuDiscoveryGameTests::paidDepositsKeepItemsLocked);
        register(tests, "deposit_discovery_and_selection", TmuDiscoveryGameTests::depositDiscoveryAndSelection);
        register(tests, "paid_unlock_is_atomic", TmuDiscoveryGameTests::paidUnlockIsAtomic);
        register(tests, "discovery_modes_share_one_persistent_account", TmuDiscoveryGameTests::discoveryModesShareOnePersistentAccount);
        register(tests, "locked_catalog_search_and_sort", TmuDiscoveryGameTests::lockedCatalogSearchAndSort);
        register(tests, "registration_and_shape", TmuGameTests::registrationAndShape);
        register(tests, "menu_and_deposit", TmuGameTests::menuAndDeposit);
        register(tests, "catalog_navigation_and_personal_balance", TmuGameTests::catalogNavigationAndPersonalBalance);
        register(tests, "balance_cycle_and_packet_round_trip", TmuGameTests::balanceCycleAndPacketRoundTrip);
        register(tests, "output_capacity_and_penalty", TmuGameTests::outputCapacityAndPenalty);
        register(tests, "non_stackable_and_quantities", TmuGameTests::nonStackableAndQuantities);
        register(tests, "persistence_and_legacy_migration", TmuGameTests::persistenceAndLegacyMigration);
        register(tests, "price_and_catalog_rules", TmuGameTests::priceAndCatalogRules);
        register(tests, "favorite_menu_and_ordering", TmuGameTests::favoriteMenuAndOrdering);
        register(tests, "entry_prices_and_metadata", TmuGameTests::entryPricesAndMetadata);
        register(tests, "tooltip_and_custom_prices", TmuGameTests::tooltipAndCustomPrices);
        register(tests, "horizontal_facing", TmuGameTests::horizontalFacing);
        register(tests, "economy_audit", TmuGameTests::economyAudit);
        register(tests, "generated_chest_opens_and_connects", TmuGeneratedGameTests::generatedChestOpensAndConnects);
        register(tests, "generated_furnace_processes_generated_inputs", TmuGeneratedGameTests::generatedFurnaceProcessesGeneratedInputs);
        register(tests, "generated_functional_blocks_place", TmuGeneratedGameTests::generatedFunctionalBlocksPlace);
        register(tests, "generated_materials_work_in_vanilla_stations", TmuGeneratedGameTests::generatedMaterialsWorkInVanillaStations);
        register(tests, "marked_shulker_remains_a_container", TmuGeneratedGameTests::markedShulkerRemainsAContainer);
        register(tests, "generated_materials_brew_and_dispense", TmuGeneratedGameTests::generatedMaterialsBrewAndDispense);
        register(tests, "generated_equipment_uses_and_keeps_its_metadata", TmuGeneratedGameTests::generatedEquipmentUsesAndKeepsItsMetadata);
        register(tests, "marked_buckets_and_vehicles_use_vanilla_actions", TmuGeneratedGameTests::markedBucketsAndVehiclesUseVanillaActions);
        register(tests, "generated_pearl_and_marked_potion_can_be_used", TmuGeneratedGameTests::generatedPearlAndMarkedPotionCanBeUsed);
        register(tests, "generated_chest_return_retains_penalty_after_serialization", TmuGeneratedGameTests::generatedChestReturnRetainsPenaltyAfterSerialization);
        register(tests, "administrative_prices_and_live_trading", TmuPriceGameTests::administrativePricesAndLiveTrading);
        register(tests, "exact_stack_tooltips", TmuPriceGameTests::exactStackTooltips);
        register(tests, "recipe_quantities_alternatives_and_chains", TmuRecipeGameTests::quantitiesAlternativesAndChains);
        register(tests, "recipe_cycles_and_unsafe_inputs", TmuRecipeGameTests::cyclesAndUnsafeInputs);
        register(tests, "recipe_reload_and_derived_trades", TmuRecipeGameTests::reloadAndTradeDerivedItems);
        tests.register(bus);
    }

    private static void register(DeferredRegister<Consumer<GameTestHelper>> tests, String name, TestBody body) {
        tests.register(name, () -> test -> {
            try {
                body.run(test);
            } catch (RuntimeException exception) {
                throw exception;
            } catch (Exception exception) {
                throw new IllegalStateException("GameTest failed: " + name, exception);
            }
        });
    }

    @FunctionalInterface
    private interface TestBody {
        void run(GameTestHelper test) throws Exception;
    }
}
