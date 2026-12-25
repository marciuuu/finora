package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @Test
    void acceptsValidPositiveAmountWithUpToTwoDecimalPlaces() {
        Money money = Money.of(new BigDecimal("10.50"));

        assertThat(money.amount()).isEqualByComparingTo("10.5000");
        assertThat(money.amount().scale()).isEqualTo(4);
        assertThat(money.currency()).isEqualTo(CurrencyCode.BRL);
        assertThat(money.toPlainString()).isEqualTo("10.50");
    }

    @Test
    void acceptsWholeNumberSingleDecimalPlaceAndMaxNumeric19_4Value() {
        Money whole = Money.of(new BigDecimal("25"));
        Money oneDecimal = Money.of("0.1");
        Money maxFromString = Money.of("999999999999999.99");
        Money maxFromBigDecimal = Money.of(new BigDecimal("999999999999999.99"));

        assertThat(whole.toPlainString()).isEqualTo("25.00");
        assertThat(oneDecimal.toPlainString()).isEqualTo("0.10");
        assertThat(maxFromString.toPlainString()).isEqualTo("999999999999999.99");
        assertThat(maxFromBigDecimal.toPlainString()).isEqualTo("999999999999999.99");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1", "-0.01", "0.001", "10.123", "10.500"})
    void rejectsZeroNegativeOrMoreThanTwoDecimalPlacesOnInput(String invalidAmount) {
        assertThatThrownBy(() -> Money.of(new BigDecimal(invalidAmount)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of(invalidAmount))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1E+999999999", "1E+20", "1e1", "1000000000000000.00", "99999999999999999999.99"})
    void rejectsScientificNotationAndAmountsExceeding15IntegerDigits(String dangerousOrOverflowAmount) {
        assertThatThrownBy(() -> Money.of(dangerousOrOverflowAmount))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsBigDecimalWithHugeExponentOrOver15IntegerDigitsWithoutMaterializingScale() {
        assertThatThrownBy(() -> Money.of(new BigDecimal("1E+999999999")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of(new BigDecimal("1000000000000000.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNullOrBlankOrMalformedString() {
        assertThatThrownBy(() -> Money.of((BigDecimal) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of((String) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of("   "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of("abc"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fromPersistenceAcceptsScaleFourFromDatabase() {
        Money money = Money.fromPersistence(new BigDecimal("45.9000"), CurrencyCode.BRL);

        assertThat(money.amount()).isEqualByComparingTo("45.9000");
        assertThat(money.amount().scale()).isEqualTo(4);
        assertThat(money.toPlainString()).isEqualTo("45.90");
    }

    @Test
    void fromPersistenceRejectsNonPositiveOrNullCurrency() {
        assertThatThrownBy(() -> Money.fromPersistence(BigDecimal.ZERO, CurrencyCode.BRL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.fromPersistence(new BigDecimal("10.00"), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addsTwoMoneyValuesWithExactDecimalPrecision() {
        Money first = Money.of("0.10");
        Money second = Money.of("0.20");

        Money sum = first.add(second);

        assertThat(sum.toPlainString()).isEqualTo("0.30");
    }

    @Test
    void appliesHalfEvenBankersRoundingOnDisplayScale() {
        assertThat(Money.fromPersistence(new BigDecimal("10.1250"), CurrencyCode.BRL).toPlainString())
                .isEqualTo("10.12");
        assertThat(Money.fromPersistence(new BigDecimal("10.1350"), CurrencyCode.BRL).toPlainString())
                .isEqualTo("10.14");
        assertThat(Money.fromPersistence(new BigDecimal("10.1450"), CurrencyCode.BRL).toPlainString())
                .isEqualTo("10.14");
        assertThat(Money.fromPersistence(new BigDecimal("10.1550"), CurrencyCode.BRL).toPlainString())
                .isEqualTo("10.16");
    }

    @Test
    void acceptsSmallestPositiveValueAndTrimsWhitespaceOnStringInput() {
        Money smallest = Money.of("0.01");
        Money trimmed = Money.of("  10.50  ");

        assertThat(smallest.toPlainString()).isEqualTo("0.01");
        assertThat(trimmed.toPlainString()).isEqualTo("10.50");
    }

    @ParameterizedTest
    @ValueSource(strings = {"10,50", "R$ 10.50", "+10.50", ".50", "10.", "10.50.00"})
    void rejectsNonPlainDecimalFormatsOnStringInput(String malformed) {
        assertThatThrownBy(() -> Money.of(malformed))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fromPersistenceEnforcesPrecisionLimitsAndAcceptsRedundantTrailingZeros() {
        Money withExtraTrailingZeros = Money.fromPersistence(new BigDecimal("10.123400"), CurrencyCode.BRL);
        assertThat(withExtraTrailingZeros.amount()).isEqualByComparingTo("10.1234");
        assertThat(withExtraTrailingZeros.amount().scale()).isEqualTo(4);

        assertThatThrownBy(() -> Money.fromPersistence(null, CurrencyCode.BRL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.fromPersistence(new BigDecimal("-0.0001"), CurrencyCode.BRL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.fromPersistence(new BigDecimal("10.12345"), CurrencyCode.BRL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.fromPersistence(new BigDecimal("1000000000000000.0000"), CurrencyCode.BRL))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNullOperandOnAddAndMaintainsEqualsHashCodeContract() {
        Money a = Money.of("10.5");
        Money b = Money.of("10.50");
        Money c = Money.fromPersistence(new BigDecimal("10.5000"), CurrencyCode.BRL);

        assertThat(a).isEqualTo(b).isEqualTo(c);
        assertThat(a.hashCode()).isEqualTo(b.hashCode()).isEqualTo(c.hashCode());
        assertThat(a.toString()).isEqualTo("Money[amount=10.50, currency=BRL]");

        assertThatThrownBy(() -> a.add(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
