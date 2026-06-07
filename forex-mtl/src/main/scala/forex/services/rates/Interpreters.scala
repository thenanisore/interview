package forex.services.rates

import cats.Applicative
import cats.effect.Async
import cats.effect.kernel.Resource
import forex.config.OneFrameConfig
import forex.services.rates.interpreters._
import forex.services.rates.interpreters.oneframe._
import org.http4s.client.Client

object Interpreters {
  def dummy[F[_]: Applicative]: Algebra[F] =
    new Dummy[F]()

  def live[F[_]: Async](config: OneFrameConfig, http: Client[F]): Resource[F, Algebra[F]] =
    OneFrameService.resource(config, http)
}
