package forex.services.rates.interpreters.oneframe

import cats.effect.implicits.effectResourceOps
import cats.effect.{ Async, Ref, Resource }
import cats.implicits._
import forex.config.OneFrameConfig
import forex.domain.{ Currency, Rate }
import forex.services.rates.Algebra
import forex.services.rates.errors._
import org.http4s.client.Client

class Live[F[_]: Async](
    config: OneFrameConfig,
    client: OneFrameClient[F],
    cache: Ref[F, Option[Map[Rate.Pair, Rate]]]
) extends Algebra[F] {

  override def get(pair: Rate.Pair): F[Error Either Rate] =
    cache.get.map(
      _.flatMap(_.get(pair)).toRight(
        Error.OneFrameLookupFailed(show"Missing rates for pair: $pair")
      )
    )

  private val updateCache: F[Unit] = {
    client
      .fetchAll(Live.allCurrencyPairs)
      .flatMap(rates => cache.set(rates.some))
  }

  private def updateCacheJob: F[Unit] =
    // TODO: log error
    (updateCache.handleErrorWith(_ => Async[F].unit) *> Async[F].sleep(config.refreshInterval)).foreverM
}

object Live {

  private[oneframe] val allCurrencyPairs: List[Rate.Pair] = {
    val all = Currency.values.toList.sortBy(_.show)
    all.flatMap(cur => all.map(Rate.Pair(cur, _)).filterNot(p => p.from == p.to))
  }

  def resource[F[_]: Async](config: OneFrameConfig, http: Client[F]): Resource[F, Live[F]] =
    for {
      cache <- Ref.of[F, Option[Map[Rate.Pair, Rate]]](None).toResource
      client = OneFrameClient.live(config, http)
      live   = new Live[F](config, client, cache)
      _ <- Resource.make(Async[F].start(live.updateCacheJob))(_.cancel)
    } yield live
}
