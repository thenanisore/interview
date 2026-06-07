package forex.services.rates.interpreters.oneframe

import cats.effect.implicits.effectResourceOps
import cats.effect.{ Async, Ref, Resource }
import cats.implicits._
import forex.config.OneFrameConfig
import forex.domain.{ Currency, Rate }
import forex.services.rates.Algebra
import forex.services.rates.errors._
import org.http4s.client.Client
import org.typelevel.log4cats.slf4j.Slf4jFactory
import org.typelevel.log4cats.{ Logger, SelfAwareLogger }

class Live[F[_]: Async: Logger](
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

  def isReady: F[Boolean] = cache.get.map(_.isDefined)

  private val updateCache: F[Unit] =
    for {
      _     <- Logger[F].info("Updating FX cache")
      rates <- client.fetchAll(Live.allCurrencyPairs)
      _     <- cache.set(rates.some)
      _     <- Logger[F].info(s"FX cache successfully updated (${rates.size} pairs loaded)")
    } yield ()

  private def updateCacheJob: F[Unit] =
    (updateCache.handleErrorWith(e => Logger[F].error(e)("Failed to update cache")) *>
      Logger[F].info(s"Next update scheduled in ${config.refreshInterval}") *>
      Async[F].sleep(config.refreshInterval)).foreverM
}

object Live {
  private[oneframe] val allCurrencyPairs: List[Rate.Pair] = {
    val all = Currency.values.toList.sortBy(_.show)
    all.flatMap(cur => all.map(Rate.Pair(cur, _)).filterNot(p => p.from == p.to))
  }

  def resource[F[_]: Async](
      config: OneFrameConfig,
      http: Client[F]
  ): Resource[F, Live[F]] = {
    implicit val logger: SelfAwareLogger[F] = Slf4jFactory.create[F].getLoggerFromName("OneFrameClientLive")

    for {
      cache <- Ref.of[F, Option[Map[Rate.Pair, Rate]]](None).toResource
      client = OneFrameClient.live(config, http)
      live   = new Live[F](config, client, cache)
      _ <- Resource.make(Async[F].start(live.updateCacheJob))(_.cancel)
    } yield live
  }
}
