import sbt.*

object Dependencies {

  object Versions {
    val cats       = "2.13.0"
    val catsEffect = "3.7.0"
    val fs2        = "3.13.0"
    val http4s     = "0.23.32"
    val circe      = "0.14.4"
    val pureConfig = "0.17.10"

    val kindProjector = "0.13.4"
    val logback       = "1.5.34"
    val log4cats      = "2.8.0"

    val munitCatsEffect = "2.2.0"
    val munitScalaCheck = "1.3.0"
  }

  object Libraries {
    // Compiler plugins
    lazy val kindProjector = "org.typelevel" %% "kind-projector" % Versions.kindProjector cross CrossVersion.full

    // Runtime
    object Logging {
      lazy val logback  = "ch.qos.logback" % "logback-classic" % Versions.logback
      lazy val log4cats = "org.typelevel"  %% "log4cats-slf4j" % Versions.log4cats
    }

    lazy val fs2 = "co.fs2" %% "fs2-core" % Versions.fs2

    object Pureconfig {
      lazy val lib  = "com.github.pureconfig" %% "pureconfig"      % Versions.pureConfig
      lazy val ip4s = "com.github.pureconfig" %% "pureconfig-ip4s" % Versions.pureConfig
    }

    object Cats {
      lazy val core   = "org.typelevel" %% "cats-core"   % Versions.cats
      lazy val effect = "org.typelevel" %% "cats-effect" % Versions.catsEffect
    }

    object Http4s {
      def module(artifact: String): ModuleID = "org.http4s" %% artifact % Versions.http4s

      lazy val dsl    = module("http4s-dsl")
      lazy val server = module("http4s-ember-server")
      lazy val client = module("http4s-ember-client")
      lazy val circe  = module("http4s-circe")
    }

    object Circe {
      def module(artifact: String): ModuleID = "io.circe" %% artifact % Versions.circe

      lazy val core          = module("circe-core")
      lazy val generic       = module("circe-generic")
      lazy val genericExtras = module("circe-generic-extras")
      lazy val parser        = module("circe-parser")
    }

    // Test
    object MUnit {
      lazy val catsEffect = "org.typelevel" %% "munit-cats-effect" % Versions.munitCatsEffect
      lazy val scalaCheck = "org.scalameta" %% "munit-scalacheck"  % Versions.munitScalaCheck
    }
  }
}
