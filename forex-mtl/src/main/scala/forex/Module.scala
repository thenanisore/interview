package forex

import cats.effect.{ Async, Resource }
import cats.implicits._
import forex.config.{ ApplicationConfig, HttpClientConfig }
import forex.http.health.HealthHttpRoutes
import forex.http.rates.RatesHttpRoutes
import forex.programs._
import forex.services._
import forex.services.rates.interpreters.oneframe.Live
import fs2.io.net.Network
import org.http4s._
import org.http4s.client.Client
import org.http4s.client.middleware.{ Logger, Retry, RetryPolicy }
import org.http4s.ember.client.EmberClientBuilder
import org.http4s.implicits._
import org.http4s.server.middleware.{ AutoSlash, Timeout }
import org.typelevel.ci.CIString

import scala.concurrent.duration.DurationInt

class Module[F[_]: Async](
    config: ApplicationConfig,
    ratesService: RatesService[F],
    readinessProbe: F[Boolean]
) {

  private val ratesProgram: RatesProgram[F]  = RatesProgram[F](ratesService)
  private val ratesHttpRoutes: HttpRoutes[F] = new RatesHttpRoutes[F](ratesProgram).routes

  private val healthHttpRoutes: HttpRoutes[F] = new HealthHttpRoutes[F](readinessProbe).routes

  type PartialMiddleware = HttpRoutes[F] => HttpRoutes[F]
  type TotalMiddleware   = HttpApp[F] => HttpApp[F]

  private val routesMiddleware: PartialMiddleware = {
    { http: HttpRoutes[F] =>
      AutoSlash(http)
    }
  }

  private val appMiddleware: TotalMiddleware = { http: HttpApp[F] =>
    Timeout(config.httpServer.timeout)(http)
  }

  private val http: HttpRoutes[F] = ratesHttpRoutes <+> healthHttpRoutes

  val httpApp: HttpApp[F] = appMiddleware(routesMiddleware(http).orNotFound)
}

object Module {

  private def makeHttpClient[F[_]: Async: Network](config: HttpClientConfig): Resource[F, Client[F]] = {
    val sensitiveHeaders = Headers.SensitiveHeaders ++ Set("token").map(CIString.apply)
    for {
      client <- EmberClientBuilder
                 .default[F]
                 .withIdleConnectionTime(config.idleTimeout)
                 .withTimeout(config.requestTimeout)
                 .build
      withLogging = Logger[F](
        logHeaders = true,
        logBody = true,
        redactHeadersWhen = sensitiveHeaders.contains
      )(client)
      withRetry = Retry[F](
        policy = RetryPolicy(
          RetryPolicy.exponentialBackoff(
            maxWait = 1.minute,
            maxRetry = config.maxRetries
          )
        ),
        redactHeaderWhen = sensitiveHeaders.contains
      )(withLogging)
    } yield withRetry
  }

  def resource[F[_]: Async: Network](config: ApplicationConfig): Resource[F, Module[F]] =
    for {
      client       <- makeHttpClient(config.httpClient)
      ratesService <- Live.resource(config.oneFrame, client)
      readinessProbe = ratesService.isReady
    } yield new Module[F](config, ratesService, readinessProbe)
}
