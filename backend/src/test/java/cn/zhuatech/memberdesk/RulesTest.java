package cn.zhuatech.memberdesk;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RulesTest {
  @ParameterizedTest
  @ValueSource(strings = {"0", "0.00", "1.000", "-1", "1e3", " 1", "1000000", "NaN", "01", "0.001"})
  void rejectsInvalidAmounts(String amount) {
    assertThrows(Problem.class, () -> Rules.money(amount));
  }

  @Test
  void exactCents() {
    assertEquals(1, Rules.money("0.01"));
    assertEquals(99999999, Rules.money("999999.99"));
  }

  @Test
  void balances() {
    assertThrows(Problem.class, () -> Rules.check(-1, "余额"));
    assertThrows(Problem.class, () -> Rules.check(1000000000L, "积分"));
  }

  @Test
  void tiers() {
    assertEquals(3, Rules.rate("金卡"));
    assertThrows(Problem.class, () -> Rules.rate("钻石卡"));
  }

  @Test
  void passwordBytes() {
    assertThrows(Problem.class, () -> Rules.password("测".repeat(25)));
  }
}
