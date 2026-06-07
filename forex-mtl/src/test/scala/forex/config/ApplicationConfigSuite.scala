package forex.config

import com.typesafe.config.ConfigValueFactory
import munit.FunSuite
import org.http4s.Uri
import pureconfig.ConfigSource
import pureconfig.generic.auto._
import pureconfig.module.ip4s._

import scala.annotation.nowarn

@nowarn("msg=unused import")
class ApplicationConfigSuite extends FunSuite {

  import ConfigReaders._

  private val validOneFrameConf =
    """
      |{
      |  scheme = "http"
      |  host = "localhost"
      |  port = 8081
      |  token = "test-token"
      |  refresh-interval = 240 seconds
      |}
      |""".stripMargin

  test("schemeReader parses http") {
    val result = ConfigReaders.schemeReader.from(ConfigValueFactory.fromAnyRef("http"))
    assertEquals(result, Right(Uri.Scheme.http))
  }

  test("schemeReader parses https") {
    val result = ConfigReaders.schemeReader.from(ConfigValueFactory.fromAnyRef("https"))
    assertEquals(result, Right(Uri.Scheme.https))
  }

  test("schemeReader rejects invalid scheme") {
    val result = ConfigReaders.schemeReader.from(ConfigValueFactory.fromAnyRef("ftp!!"))
    assert(result.isLeft)
  }

  test("OneFrameConfig loads valid config") {
    val result = ConfigSource.string(validOneFrameConf).load[OneFrameConfig]
    assert(result.isRight, result)
    val config = result.toOption.get
    assertEquals(config.scheme, Uri.Scheme.http)
    assertEquals(config.port.value, 8081)
    assertEquals(config.token, "test-token")
  }
}
