package forex.http.health

import cats.effect.Sync
import cats.implicits._
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router

class HealthHttpRoutes[F[_]: Sync](isReady: F[Boolean]) extends Http4sDsl[F] {

  private val httpRoutes: HttpRoutes[F] = HttpRoutes.of[F] {
    case GET -> Root / "health" => Ok("ok")
    case GET -> Root / "ready" =>
      isReady.flatMap { ready =>
        if (ready) Ok("ok") else ServiceUnavailable()
      }
  }

  val routes: HttpRoutes[F] = Router("" -> httpRoutes)
}
