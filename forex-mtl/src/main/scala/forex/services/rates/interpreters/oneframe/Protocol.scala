package forex.services.rates.interpreters.oneframe

import forex.domain.Currency
import io.circe.Decoder
import io.circe.generic.extras.Configuration
import io.circe.generic.extras.semiauto.deriveConfiguredDecoder

import java.time.OffsetDateTime

object Protocol {

  private implicit val configuration: Configuration = Configuration.default.withSnakeCaseMemberNames

  type Response = List[OneFrameRate]

  final case class OneFrameRate(
      from: Currency,
      to: Currency,
      bid: BigDecimal,
      ask: BigDecimal,
      price: BigDecimal,
      timeStamp: OffsetDateTime
  )

  implicit val currencyDecoder: Decoder[Currency] =
    Decoder[String].emap(s => Currency.fromString(s).toRight(s"Unknown currency: $s"))

  implicit val rateDecoder: Decoder[OneFrameRate] = deriveConfiguredDecoder

  final case class ErrorResponse(error: String)

  implicit val errorResponseDecoder: Decoder[ErrorResponse] = deriveConfiguredDecoder
}
