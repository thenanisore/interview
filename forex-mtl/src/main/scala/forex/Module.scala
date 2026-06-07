package forex

import cats.effect.{ Async, Resource }
import forex.config.ApplicationConfig
import forex.http.rates.RatesHttpRoutes
import forex.programs._
import forex.services._
import forex.services.rates.interpreters.oneframe.Live
import fs2.io.net.Network
import org.http4s._
import org.http4s.client.Client
import org.http4s.client.middleware.Logger
import org.http4s.ember.client.EmberClientBuilder
import org.http4s.implicits._
import org.http4s.server.middleware.{ AutoSlash, Timeout }
import org.typelevel.ci.CIString

class Module[F[_]: Async](config: ApplicationConfig, ratesService: RatesService[F]) {

  private val ratesProgram: RatesProgram[F] = RatesProgram[F](ratesService)

  private val ratesHttpRoutes: HttpRoutes[F] = new RatesHttpRoutes[F](ratesProgram).routes

  type PartialMiddleware = HttpRoutes[F] => HttpRoutes[F]
  type TotalMiddleware   = HttpApp[F] => HttpApp[F]

  private val routesMiddleware: PartialMiddleware = {
    { http: HttpRoutes[F] =>
      AutoSlash(http)
    }
  }

  private val appMiddleware: TotalMiddleware = { http: HttpApp[F] =>
    Timeout(config.http.timeout)(http)
  }

  private val http: HttpRoutes[F] = ratesHttpRoutes

  val httpApp: HttpApp[F] = appMiddleware(routesMiddleware(http).orNotFound)
}

object Module {

  private def makeHttpClient[F[_]: Async: Network]: Resource[F, Client[F]] = {
    val sensitiveHeaders = Headers.SensitiveHeaders ++ Set("token").map(CIString.apply)
    for {
      client <- EmberClientBuilder.default[F].build
      withLogging = Logger[F](
        logHeaders = true,
        logBody = true,
        redactHeadersWhen = sensitiveHeaders.contains
      )(client)
    } yield withLogging
  }

  def resource[F[_]: Async: Network](config: ApplicationConfig): Resource[F, Module[F]] =
    for {
      client <- makeHttpClient
      ratesService <- Live.resource(config.oneFrame, client)
    } yield new Module[F](config, ratesService)
}
