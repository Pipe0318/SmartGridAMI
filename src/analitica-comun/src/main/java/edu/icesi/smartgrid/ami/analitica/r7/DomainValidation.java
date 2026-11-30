package edu.icesi.smartgrid.ami.analitica.r7;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

final class DomainValidation {
    private static final Set<QualityFlag> INVALID_FLAGS = Set.of(
            QualityFlag.DUPLICATE_CONFLICT, QualityFlag.NEGATIVE_INPUT_ENERGY,
            QualityFlag.UNKNOWN_POWER_SIGN, QualityFlag.TOPOLOGY_CONFLICT,
            QualityFlag.TOPOLOGY_ORPHAN, QualityFlag.NON_DECIMAL_INPUT,
            QualityFlag.UNIT_UNRESOLVED, QualityFlag.INTERVAL_OVERLAP,
            QualityFlag.SOURCE_SEMANTICS_UNRESOLVED);
    private static final Set<QualityFlag> INCOMPLETE_FLAGS = Set.of(
            QualityFlag.MISSING_MACRO, QualityFlag.MISSING_EXPECTED_SMART_METER,
            QualityFlag.MISSING_EXPECTED_TRANSFORMER,
            QualityFlag.COUNTER_RESET_UNRESOLVED, QualityFlag.COUNTER_DECREASE_UNEXPLAINED,
            QualityFlag.COVERAGE_INCOMPLETE, QualityFlag.COVERAGE_UNKNOWN,
            QualityFlag.BOUNDARY_UNALLOCATED);

    private DomainValidation() { }

    static String token(String value, String field) {
        Objects.requireNonNull(value, field + " is required");
        if (value.isBlank() || !value.equals(value.strip()) || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + " must be a non-blank token without surrounding whitespace or control characters");
        }
        return value;
    }

    static Set<QualityFlag> immutableFlags(Set<QualityFlag> flags) {
        Objects.requireNonNull(flags, "qualityFlags is required");
        if (flags.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("qualityFlags cannot contain null");
        }
        EnumSet<QualityFlag> copy = flags.isEmpty()
                ? EnumSet.noneOf(QualityFlag.class)
                : EnumSet.copyOf(flags);
        return Collections.unmodifiableSet(copy);
    }

    static void validateEnergyState(BigDecimal energyKwh, BigDecimal coverageFraction,
                                    EnergyQualityStatus status, Set<QualityFlag> flags) {
        Objects.requireNonNull(status, "qualityStatus is required");
        if (energyKwh != null && energyKwh.signum() < 0 && status != EnergyQualityStatus.INVALID) {
            throw new IllegalArgumentException("negative input energy must be marked INVALID");
        }
        if (coverageFraction != null
                && (coverageFraction.signum() < 0 || coverageFraction.compareTo(BigDecimal.ONE) > 0)) {
            throw new IllegalArgumentException("coverageFraction must be between 0 and 1 inclusive");
        }
        switch (status) {
            case VALID -> {
                if (energyKwh == null || coverageFraction == null) {
                    throw new IllegalArgumentException("VALID energy requires a known value and coverage");
                }
                rejectFlags(flags, INVALID_FLAGS, "VALID energy cannot carry invalid-input flags");
                rejectFlags(flags, INCOMPLETE_FLAGS, "VALID energy cannot carry incomplete-input flags");
            }
            case INCOMPLETE -> {
                if (!hasAny(flags, INCOMPLETE_FLAGS)) {
                    throw new IllegalArgumentException("INCOMPLETE energy requires an incomplete-quality flag");
                }
                rejectFlags(flags, INVALID_FLAGS, "INCOMPLETE energy cannot carry invalid-input flags");
            }
            case INVALID -> {
                if (!hasAny(flags, INVALID_FLAGS)) {
                    throw new IllegalArgumentException("INVALID energy requires an invalid-input flag");
                }
            }
        }
    }

    static void validateBalance(int expectedCount, int observedCount, BigDecimal coverageFraction,
                                BigDecimal macroKwh, BigDecimal smartKwh, BigDecimal lossKwh,
                                BigDecimal lossPct, BalanceQualityStatus status,
                                Set<QualityFlag> flags, EnergyClassification classification) {
        if (expectedCount < 0 || observedCount < 0 || observedCount > expectedCount) {
            throw new IllegalArgumentException("balance counts must satisfy 0 <= observed <= expected");
        }
        if (coverageFraction != null
                && (coverageFraction.signum() < 0 || coverageFraction.compareTo(BigDecimal.ONE) > 0)) {
            throw new IllegalArgumentException("coverageFraction must be between 0 and 1 inclusive");
        }
        Objects.requireNonNull(status, "qualityStatus is required");
        Objects.requireNonNull(classification, "classification is required");

        switch (status) {
            case VALID -> {
                requireTotals(macroKwh, smartKwh, lossKwh, lossPct);
                requireConsistentResidual(macroKwh, smartKwh, lossKwh);
                if (macroKwh.signum() <= 0 || smartKwh.signum() < 0
                        || lossKwh.signum() < 0 || percentageSignContradictsLoss(lossKwh, lossPct)) {
                    throw new IllegalArgumentException("VALID balance requires a positive macro and a percentage consistent in sign with loss");
                }
                if (expectedCount == 0 || observedCount != expectedCount || coverageFraction == null) {
                    throw new IllegalArgumentException("VALID balance requires a non-empty fully observed population and known coverage");
                }
                validateResidualReviewFlags(lossKwh, flags, false);
                if (hasAny(flags, INVALID_FLAGS) || hasAny(flags, INCOMPLETE_FLAGS)
                        || flags.contains(QualityFlag.NEGATIVE_RESIDUAL)
                        || flags.contains(QualityFlag.ZERO_MACRO_INPUT)
                        || flags.contains(QualityFlag.REVIEW_REQUIRED)
                        || flags.contains(QualityFlag.NO_ASSOCIATED_SMART_METERS)
                        || flags.contains(QualityFlag.PARTIAL_DIAGNOSTIC_ONLY)) {
                    throw new IllegalArgumentException("VALID balance carries a flag incompatible with complete evaluation");
                }
            }
            case INCOMPLETE -> {
                requireNoOfficialTotals(macroKwh, smartKwh, lossKwh, lossPct);
                requireNotEvaluable(classification);
                if (!hasAny(flags, INCOMPLETE_FLAGS)) {
                    throw new IllegalArgumentException("INCOMPLETE balance requires an incomplete-quality flag");
                }
                if (hasAny(flags, INVALID_FLAGS)) {
                    throw new IllegalArgumentException("INCOMPLETE balance cannot carry invalid-input flags");
                }
            }
            case INVALID -> {
                requireNoOfficialTotals(macroKwh, smartKwh, lossKwh, lossPct);
                requireNotEvaluable(classification);
                if (!hasAny(flags, INVALID_FLAGS)) {
                    throw new IllegalArgumentException("INVALID balance requires an invalid-quality flag");
                }
            }
            case ZERO_MACRO -> {
                Objects.requireNonNull(macroKwh, "ZERO_MACRO balance requires macro energy");
                Objects.requireNonNull(smartKwh, "ZERO_MACRO balance requires smart energy");
                Objects.requireNonNull(lossKwh, "ZERO_MACRO balance requires absolute loss");
                if (macroKwh.signum() != 0 || smartKwh.signum() < 0 || lossPct != null) {
                    throw new IllegalArgumentException("ZERO_MACRO requires a zero denominator and a null percentage");
                }
                if (expectedCount == 0 || observedCount != expectedCount || coverageFraction == null
                        || hasAny(flags, INVALID_FLAGS) || hasAny(flags, INCOMPLETE_FLAGS)) {
                    throw new IllegalArgumentException("ZERO_MACRO requires complete known inputs");
                }
                requireConsistentResidual(macroKwh, smartKwh, lossKwh);
                validateResidualReviewFlags(lossKwh, flags, true);
                requireNotEvaluable(classification);
                if (!flags.contains(QualityFlag.ZERO_MACRO_INPUT)) {
                    throw new IllegalArgumentException("ZERO_MACRO balance requires ZERO_MACRO_INPUT");
                }
                if (smartKwh.signum() > 0 && !flags.contains(QualityFlag.REVIEW_REQUIRED)) {
                    throw new IllegalArgumentException("zero macro with positive smart energy requires a review flag");
                }
            }
            case REVIEW_REQUIRED -> {
                requireTotals(macroKwh, smartKwh, lossKwh, lossPct);
                requireConsistentResidual(macroKwh, smartKwh, lossKwh);
                if (macroKwh.signum() <= 0 || smartKwh.signum() < 0
                        || percentageSignContradictsLoss(lossKwh, lossPct)) {
                    throw new IllegalArgumentException("REVIEW_REQUIRED requires a positive macro and nonnegative input energy");
                }
                validateResidualReviewFlags(lossKwh, flags, true);
                if (expectedCount == 0 || observedCount != expectedCount || coverageFraction == null
                        || hasAny(flags, INVALID_FLAGS) || hasAny(flags, INCOMPLETE_FLAGS)) {
                    throw new IllegalArgumentException("REVIEW_REQUIRED requires complete known inputs");
                }
                requireNotEvaluable(classification);
                if (!flags.contains(QualityFlag.REVIEW_REQUIRED)
                        && !flags.contains(QualityFlag.NEGATIVE_RESIDUAL)) {
                    throw new IllegalArgumentException("REVIEW_REQUIRED balance requires a review flag");
                }
            }
            case EMPTY_POPULATION -> {
                if (expectedCount != 0 || observedCount != 0) {
                    throw new IllegalArgumentException("EMPTY_POPULATION requires zero expected and observed members");
                }
                requireNotEvaluable(classification);
                if (!flags.contains(QualityFlag.NO_ASSOCIATED_SMART_METERS)) {
                    throw new IllegalArgumentException("EMPTY_POPULATION requires NO_ASSOCIATED_SMART_METERS");
                }
                if (hasAny(flags, INVALID_FLAGS) || hasAny(flags, INCOMPLETE_FLAGS)) {
                    throw new IllegalArgumentException("EMPTY_POPULATION cannot also be invalid or incomplete");
                }
                if (anyTotals(macroKwh, smartKwh, lossKwh, lossPct)) {
                    Objects.requireNonNull(macroKwh, "diagnostic macroKwh is required");
                    Objects.requireNonNull(smartKwh, "diagnostic smartKwh is required");
                    Objects.requireNonNull(lossKwh, "diagnostic lossKwh is required");
                    requireConsistentResidual(macroKwh, smartKwh, lossKwh);
                    if (macroKwh.signum() < 0 || smartKwh.signum() < 0) {
                        throw new IllegalArgumentException("diagnostic population totals require nonnegative input energy");
                    }
                    validateResidualReviewFlags(lossKwh, flags, false);
                    if (macroKwh.signum() == 0) {
                        if (lossPct != null || !flags.contains(QualityFlag.ZERO_MACRO_INPUT)) {
                            throw new IllegalArgumentException("zero-macro population diagnostic requires a null percentage and ZERO_MACRO_INPUT");
                        }
                    } else if (lossPct == null || percentageSignContradictsLoss(lossKwh, lossPct)
                            || flags.contains(QualityFlag.ZERO_MACRO_INPUT)) {
                        throw new IllegalArgumentException("positive-macro population diagnostic requires a coherent percentage");
                    }
                }
            }
        }
    }

    private static void requireTotals(BigDecimal macro, BigDecimal smart, BigDecimal loss, BigDecimal pct) {
        Objects.requireNonNull(macro, "macroKwh is required for this balance state");
        Objects.requireNonNull(smart, "smartKwh is required for this balance state");
        Objects.requireNonNull(loss, "lossKwh is required for this balance state");
        Objects.requireNonNull(pct, "lossPct is required for this balance state");
    }

    private static void requireNoOfficialTotals(BigDecimal macro, BigDecimal smart, BigDecimal loss, BigDecimal pct) {
        if (anyTotals(macro, smart, loss, pct)) {
            throw new IllegalArgumentException("incomplete or invalid balances cannot publish official totals");
        }
    }

    private static boolean anyTotals(BigDecimal macro, BigDecimal smart, BigDecimal loss, BigDecimal pct) {
        return macro != null || smart != null || loss != null || pct != null;
    }

    private static void requireConsistentResidual(BigDecimal macro, BigDecimal smart, BigDecimal loss) {
        if (macro.subtract(smart).compareTo(loss) != 0) {
            throw new IllegalArgumentException("lossKwh must equal macroKwh minus smartKwh");
        }
    }

    private static boolean percentageSignContradictsLoss(BigDecimal lossKwh, BigDecimal lossPct) {
        return lossKwh.signum() > 0 && lossPct.signum() < 0
                || lossKwh.signum() < 0 && lossPct.signum() > 0
                || lossKwh.signum() == 0 && lossPct.signum() != 0;
    }

    private static void validateResidualReviewFlags(BigDecimal lossKwh, Set<QualityFlag> flags,
                                                    boolean allowNegativeResidual) {
        boolean negativeResidual = lossKwh.signum() < 0;
        if (negativeResidual && (!allowNegativeResidual
                || !flags.contains(QualityFlag.NEGATIVE_RESIDUAL)
                || !flags.contains(QualityFlag.REVIEW_REQUIRED))) {
            throw new IllegalArgumentException("negative residual must be preserved with NEGATIVE_RESIDUAL and REVIEW_REQUIRED flags");
        }
        if (flags.contains(QualityFlag.NEGATIVE_RESIDUAL)
                && (!allowNegativeResidual || !flags.contains(QualityFlag.REVIEW_REQUIRED))) {
            throw new IllegalArgumentException("NEGATIVE_RESIDUAL requires a review state and REVIEW_REQUIRED flag");
        }
    }

    private static void requireNotEvaluable(EnergyClassification classification) {
        if (classification != EnergyClassification.NOT_EVALUABLE) {
            throw new IllegalArgumentException("this balance state must be NOT_EVALUABLE");
        }
    }

    private static boolean hasAny(Set<QualityFlag> actual, Set<QualityFlag> expected) {
        return actual.stream().anyMatch(expected::contains);
    }

    private static void rejectFlags(Set<QualityFlag> actual, Set<QualityFlag> rejected, String message) {
        if (hasAny(actual, rejected)) {
            throw new IllegalArgumentException(message);
        }
    }
}
