package forex

import cats.effect._
import forex.config._
import fs2.io.net.Network
import org.http4s.ember.server.EmberServerBuilder

object Main extends IOApp {

  override def run(args: List[String]): IO[ExitCode] =
    new Application[IO].resource
      .use(_ => IO.never)
      .as(ExitCode.Success) // TODO: graceful shutdown
}

class Application[F[_]: Async: Network] {

  def resource: Resource[F, Unit] =
    for {
      config <- Config.resource("app")
      module <- Module.resource(config)
      _ <- EmberServerBuilder
            .default[F]
            .withHost(config.httpServer.host)
            .withPort(config.httpServer.port)
            .withHttpApp(module.httpApp)
            .build
    } yield ()

}
