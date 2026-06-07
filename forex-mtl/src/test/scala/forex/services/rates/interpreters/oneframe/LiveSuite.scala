package forex.services.rates.interpreters.oneframe

import forex.domain.Currency
import munit.FunSuite

class LiveSuite extends FunSuite {

  test("allCurrencyPairs has no self-pairs") {
    assert(Live.allCurrencyPairs.forall(p => p.from != p.to))
  }

  test("allCurrencyPairs covers all currency combinations") {
    val n        = Currency.values.size
    val expected = n * (n - 1)
    assertEquals(Live.allCurrencyPairs.size, expected)
  }
}
