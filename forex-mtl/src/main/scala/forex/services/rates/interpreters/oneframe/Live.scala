package forex.services.rates.interpreters.oneframe

import cats.effect.implicits.effectResourceOps
import cats.effect.{Async, Ref, Resource}
import cats.implicits._
import forex.config.OneFrameConfig
import forex.domain.{Currency, Price, Rate, Timestamp}
import forex.services.rates.Algebra
import forex.services.rates.errors._
import forex.services.rates.interpreters.oneframe
import org.http4s.circe.CirceEntityDecoder._
import org.http4s.client.Client
import org.http4s.{Header, Headers, Method, Request, Uri}
import org.typelevel.ci.CIString

import scala.annotation.nowarn

class Live[F[_]: Async](
    config: OneFrameConfig,
    http: Client[F],
    cache: Ref[F, Option[Map[Rate.Pair, Rate]]]
) extends Algebra[F] {

  import Live._
  import oneframe.Protocol._

  private val root: Uri = Uri(
    scheme = Some(config.scheme),
    authority = Some(
      Uri.Authority(
        host = Uri.Host.fromIp4sHost(config.host),
        port = Some(config.port.value)
      )
    )
  )

  override def get(pair: Rate.Pair): F[Error Either Rate] =
    cache.get.map(
      _.flatMap(_.get(pair)).toRight(
        Error.OneFrameLookupFailed(show"Missing rates for pair: $pair")
      )
    )

  @nowarn
  private def fetchAll: F[Map[Rate.Pair, Rate]] = {
    val params = allCurrencyPairs.map(p => show"${p.from}${p.to}")
    val uri    = (root / "rates").withMultiValueQueryParams(Map("pair" -> params))
    val req = Request[F](
      method = Method.GET,
      uri = uri,
      headers = Headers(
        Header.Raw(CIString("token"), config.token)
      )
    )

    val resp = http.expect[Protocol.Response](req)

    resp.map { rates =>
      rates
        .map(rate => {
          val pair = Rate.Pair(rate.from, rate.to)
          pair -> Rate(pair, Price(rate.price), Timestamp(rate.timeStamp))
        })
        .toMap
    }
  }

  private val updateCache: F[Unit] = fetchAll.flatMap(rates => cache.set(rates.some))

  private def updateCacheJob: F[Unit] =
    // TODO: error handling and retries
    (updateCache *> Async[F].sleep(config.refreshInterval)).foreverM
}

object Live {

  private[oneframe] lazy val allCurrencyPairs: List[Rate.Pair] = {
    val all = Currency.values.toList.sortBy(_.show)
    all.flatMap(cur => all.map(Rate.Pair(cur, _)).filterNot(p => p.from == p.to))
  }

  def resource[F[_]: Async](config: OneFrameConfig, http: Client[F]): Resource[F, Live[F]] =
    for {
      cache <- Ref.of[F, Option[Map[Rate.Pair, Rate]]](None).toResource
      live = new Live[F](config, http, cache)
      _ <- Resource.make(Async[F].start(live.updateCacheJob))(_.cancel)
    } yield live
}
