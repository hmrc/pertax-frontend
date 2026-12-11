import play.sbt.PlayImport.*
import sbt.*

object AppDependencies {

  private val playVersion               = "play-30"
  private val cryptoVersion             = "8.4.0"
  private val scaWrapperVersion         = "6.6.0"
  private val mongoFeatureClientVersion = "2.5.0"
  private val playFrontendHmrcVersion   = "13.19.0"

  val compile: Seq[ModuleID] = Seq(
    ws,
    "uk.gov.hmrc"       %% "tax-year"                                   % "6.0.0",
    "io.lemonlabs"      %% "scala-uri"                                  % "4.0.3",
    "org.jsoup"          % "jsoup"                                      % "1.24.1",
    "org.typelevel"     %% "cats-core"                                  % "2.13.0",
    "org.typelevel"     %% "cats-effect"                                % "3.7.0",
    "org.apache.commons" % "commons-text"                               % "1.15.0",
    "uk.gov.hmrc"       %% s"sca-wrapper-$playVersion"                  % scaWrapperVersion,
    "uk.gov.hmrc"       %% s"play-frontend-hmrc-$playVersion"           % playFrontendHmrcVersion,
    "uk.gov.hmrc"       %% s"mongo-feature-toggles-client-$playVersion" % mongoFeatureClientVersion,
    "uk.gov.hmrc"       %% s"crypto-json-$playVersion"                  % cryptoVersion
  )

  val test: Seq[ModuleID] = Seq(
    "uk.gov.hmrc" %% s"sca-wrapper-test-$playVersion"                  % scaWrapperVersion,
    "uk.gov.hmrc" %% s"mongo-feature-toggles-client-test-$playVersion" % mongoFeatureClientVersion
  ).map(_ % "test")

  // PTAD-449: transitive via bootstrap -> metrics-graphite -> amqp-client.
  // Remove once bootstrap ships with a fixed metrics-graphite.
  val overrides: Seq[ModuleID] = Seq(
    "io.netty"     % "netty-buffer"                       % "4.2.22.Final",
    "io.netty"     % "netty-codec"                        % "4.2.22.Final",
    "io.netty"     % "netty-codec-base"                   % "4.2.22.Final",
    "io.netty"     % "netty-codec-compression"            % "4.2.22.Final",
    "io.netty"     % "netty-codec-marshalling"            % "4.2.22.Final",
    "io.netty"     % "netty-codec-protobuf"               % "4.2.22.Final",
    "io.netty"     % "netty-common"                       % "4.2.22.Final",
    "io.netty"     % "netty-handler"                      % "4.2.22.Final",
    "io.netty"     % "netty-resolver"                     % "4.2.22.Final",
    "io.netty"     % "netty-transport"                    % "4.2.22.Final",
    "io.netty"     % "netty-transport-native-unix-common" % "4.2.22.Final",
    "com.rabbitmq" % "amqp-client"                        % "5.38.0"
  )

  val all: Seq[ModuleID] = compile ++ test
}
