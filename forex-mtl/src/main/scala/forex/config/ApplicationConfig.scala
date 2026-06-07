package forex.config

import com.comcast.ip4s.{ Host, Port }
import org.http4s.Uri
import pureconfig.ConfigReader
import pureconfig.error.CannotConvert

import scala.concurrent.duration.FiniteDuration

case class ApplicationConfig(
    httpServer: HttpServerConfig,
    httpClient: HttpClientConfig,
    oneFrame: OneFrameConfig
)

case class HttpServerConfig(
    host: Host,
    port: Port,
    timeout: FiniteDuration
)

case class HttpClientConfig(
    maxRetries: Int,
    idleTimeout: FiniteDuration,
    requestTimeout: FiniteDuration
)

case class OneFrameConfig(
    scheme: Uri.Scheme,
    host: Host,
    port: Port,
    token: String,
    refreshInterval: FiniteDuration,
)

object ConfigReaders {
  implicit val schemeReader: ConfigReader[Uri.Scheme] =
    ConfigReader[String].emap(s => Uri.Scheme.fromString(s).left.map(e => CannotConvert(s, "Uri.Scheme", e.sanitized)))
}
