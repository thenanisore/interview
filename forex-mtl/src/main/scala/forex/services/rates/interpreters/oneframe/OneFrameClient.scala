package forex.services.rates.interpreters.oneframe

import cats.Applicative
import cats.effect.Async
import cats.implicits._
import forex.config.OneFrameConfig
import forex.domain.{ Price, Rate, Timestamp }
import org.http4s.circe.CirceEntityDecoder._
import org.http4s.client.Client
import org.http4s.{ Header, Headers, Method, Request, Uri }
import org.typelevel.ci.CIString

import scala.annotation.nowarn

trait OneFrameClient[F[_]] {
  def fetchAll(pairs: List[Rate.Pair]): F[Map[Rate.Pair, Rate]]
}

object OneFrameClient {
  def live[F[_]: Async](config: OneFrameConfig, http: Client[F]): OneFrameClient[F] =
    new OneFrameClientLive[F](config, http)

  def dummy[F[_]: Applicative]: OneFrameClient[F] = new OneFrameClient[F] {
    override def fetchAll(pairs: List[Rate.Pair]): F[Map[Rate.Pair, Rate]] =
      Applicative[F].pure(pairs.map(p => p -> Rate(p, Price(BigDecimal(100)), Timestamp.now)).toMap)
  }
}

@nowarn("msg=unused import")
class OneFrameClientLive[F[_]: Async](config: OneFrameConfig, http: Client[F]) extends OneFrameClient[F] {

  import Protocol._

  private val root: Uri = Uri(
    scheme = Some(config.scheme),
    authority = Some(
      Uri.Authority(
        host = Uri.Host.fromIp4sHost(config.host),
        port = Some(config.port.value)
      )
    )
  )

  def fetchAll(pairs: List[Rate.Pair]): F[Map[Rate.Pair, Rate]] = {
    val params = pairs.map(p => show"${p.from}${p.to}")
    val uri    = (root / "rates").withMultiValueQueryParams(Map("pair" -> params))
    val req = Request[F](
      method = Method.GET,
      uri = uri,
      headers = Headers(Header.Raw(CIString("token"), config.token)),
    )
    // TODO: handle 200+error body {"error":"..."}
    http.expect[Response](req).map { rates =>
      rates.map { rate =>
        val pair = Rate.Pair(rate.from, rate.to)
        pair -> Rate(pair, Price(rate.price), Timestamp(rate.timeStamp))
      }.toMap
    }
  }
}
