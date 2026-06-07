package forex.config

import cats.effect.Resource
import cats.effect.kernel.Sync
import pureconfig.ConfigSource
import pureconfig.generic.auto._
import pureconfig.module.ip4s._

import scala.annotation.nowarn

@nowarn("msg=unused import")
object Config {

  import ConfigReaders._

  /**
    * @param path the property path inside the default configuration
    */
  def resource[F[_]: Sync](path: String): Resource[F, ApplicationConfig] =
    Resource.eval(
      Sync[F].delay(
        ConfigSource.default.at(path).loadOrThrow[ApplicationConfig]
      )
    )
}
