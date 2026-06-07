package forex.services.rates.interpreters.oneframe

import forex.domain.Currency
import io.circe.parser.decode
import munit.FunSuite

class ProtocolSuite extends FunSuite {

  import Protocol._

  test("OneFrameRate decodes valid response") {
    val json =
      """[{"from":"EUR","to":"USD","bid":0.55,"ask":0.95,"price":0.75,"time_stamp":"2026-06-07T00:07:18.569Z"}]"""
    val result = decode[Response](json)
    assert(result.isRight, result)
    val rates = result.toOption.get
    assertEquals(rates.size, 1)
    val rate = rates.head
    assertEquals(rate.from, Currency.EUR)
    assertEquals(rate.to, Currency.USD)
    assertEquals(rate.price, BigDecimal("0.75"))
  }

  test("OneFrameRate decodes multiple rates") {
    val json =
      """[
        |{"from":"EUR","to":"USD","bid":0.55,"ask":0.95,"price":0.75,"time_stamp":"2026-06-07T00:07:18.569Z"},
        |{"from":"USD","to":"JPY","bid":100.1,"ask":100.9,"price":100.5,"time_stamp":"2026-06-07T00:07:18.569Z"}
        |]""".stripMargin
    val result = decode[Response](json)
    assertEquals(result.map(_.size), Right(2))
  }

  test("OneFrameRate fails on unknown currency") {
    val json =
      """[{"from":"XXX","to":"USD","bid":0.55,"ask":0.95,"price":0.75,"time_stamp":"2026-06-07T00:07:18.569Z"}]"""
    assert(decode[Response](json).isLeft)
  }

  test("ErrorResponse decodes error") {
    val json   = """{"error":"No currency pair provided"}"""
    val result = decode[ErrorResponse](json)
    assertEquals(result, Right(ErrorResponse("No currency pair provided")))
  }

}
