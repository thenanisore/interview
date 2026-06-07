# forex-mtl

Here I will put some of my notes, assumptions and considerations during the task.

## How to run

You can build the Docker image via `sbt-native-packager` and then run `docker-compose` in the root of the subproject
directory.

```shell
$ sbt "clean; compile; test; Docker/publishLocal"
$ docker-compose up
```

Another option would be simply running it locally, for which you would need to have the OneFrame service already
running:

```shell
$ docker run -p 8081:8080 paidyinc/one-frame
```

The port `8081` is used here to avoid a conflict with the application's default port. You will also need to either put
OneFrame's host, port and token manually to `application.conf`, or provide them as env variables. For that you can
create `.env` file in the root directory of this subproject and put the necessary variables, which will automatically be
injected in the config file.

## Design considerations

Given the requirement of the rates being no older than 5 minutes, the most obvious idea is to cache the rates for 5
minutes or less, which implies at least 288 refreshes per day. Well below our budget of 1000 RPD. Since we want to leave
the room for the latency, we should choose something a bit smaller, which gives us enough time to ensure freshness while
keeping us comfortably below the quota, like 4-4.5 minutes (if the quota was tight, we could make necessary measurements
to decide).

Other possible considerations:

- With 288 refreshes we still have the "budget" of almost two thirds requests left. That leaves us with a spectrum
  between "update more often -> provide fresher data -> put more load on the external server (and potentially pay more
  money)" and "update as rare as we can -> still match the requirements -> put less load (and pay less money)". We as
  providers, are likely not interested in providing more frequent updates unless explicitly required, so I decide to
  make the refresh interval as large as we can afford.

- This is not stated in the requirements, but in real life some pairs might need more frequent updates than the others.
  They will also, naturally, be more popular in our API. Example: `USD->EUR`. I'd consider that out of scope (and not
  required).

- **Failure modes.** What if the external service is down? FX freshness vs availability, heavily depends on the
  requirements.
    - We can provide stale rates, but for some domains it may actually lead to invalid calculations, that will be later
      hard to reconcile. So, it may be preferable to actually return an error in this case.
    - Then again, as we provide a timestamp, it may be an option to put the responsibility of validation on the client
      itself. In this case, we allow for different clients to decide themselves if they can accept our data or not. Some
      clients will have very strict requirements on the freshness, but some may actually be fine with more availability
      instead.

- **Quota exhaustion.** I was going to specify the way we load the rates the first time before the server starts (cache
  warmup), but there's actually a dangerous scenario here: we do a request, then fail with an error (due to some bug),
  restart the pod, request again. If we properly configure our deployment and have enough observability, we shouldn't
  exhaust our quota so fast. We also obviously need the metrics, dashboard and alerts on the remaining quota. In any
  case, we should protect from the possible ways to exhaust the quota by mistake.
    - We should carefully configure the retries and let the team know asap. We should also properly test the serde, but
      we can't protect from the external invalid data/sudden format change. We must handle it appropriately.
    - Ideally, exponential retries should be done for (5xx) errors, NO retries should be done for (4xx). In fact, I
      checked the server, and it returns errors as 200 OK with a custom message. And as it's a bad idea to hardcode on
      literal messages, we seem to have *no* reliable way to tell apart the errors. We can, thus, retry conservatively,
      or fail-fast and alert.

- **Cache warmup.** We still need to load the cache once before the server starts accepting requests. Technically it's
  not necessary, but makes for bad client experience and potential issues. We can just sequence the initial fetch before
  the server bind in the startup, so by the time we're serving, the cache is ready. For more complex synchronization
  cases, we could use a Deferred or a countdown latch.
    - Or better, in the k8s environment, we just rely on `/ready`: the Ember server starts immediately, but the k8s
      won't route to our pod until we finish the warmup and start serving 2xx's.

- **Metrics.** I consider it out of scope for this task, but in reality we'll need to init, for example, a Prometheus
  Registry, and publish at least the JVM metrics, HTTP client metrics, and business metrics: e.g. last time updated,
  current cache size, quota left.

- **Scalability.** Out of scope, but very important to consider. As the application provides the exchange rates REST
  API, it may need to be scaled horizontally. For horizontal scalability the simple in-memory cache becomes a problem:
  several instances go and fetch the same data, rapidly exhausting our quota. This introduces the need for some kind of
  a shared cache between the instances of the proxy. It may be a simple Redis instance.
    - But just introducing it is NOT enough: now we need the synchronization of who writes when. It's usually preferable
      to have one writer instance (a fiber, a thread, a process), which will fetch and write to the shared storage, and
      multiple readers who will use the storage to serve.
    - The writer: we may either do separate microservices (API and fetch-store), separate deployments of the same
      service and different configurations, or configure a leader within our cluster (which already sounds problematic,
      to be completely honest - what if it fails?). Each option has pros and cons, e.g. separate microservices will have
      tons of duplicated code.
    - In this case I'd probably go with one codebase/two configs: no code duplication.

- **Deployment.**
    - We'll need `health`/`ready` endpoints if we're within k8s.
    - Graceful shutdown: let the in-flight API calls finish gracefully, cancel the fiber, stop accepting new connection
      and finish the remaining ones.

- **Unit tests.** Possibly also integration tests against a dockerized One-Frame.

- **Security.** Likely out of scope, but worth mentioning.
    - Authentication/authorization (e.g. jwt middleware), which we would probably need for an internal service.
    - Rate limiting. Since we're a proxy, we shield the external service, but we also need to protect ourselves. Usually
      we'll have a load balancer in front of our proxy (ingress in k8s).
    - Secret storage. We have sensitive data in our configuration (the API token), which we need to be *very* careful
      about. The secret should be safely injected in our deployment via CI/CD from the environment-specific vault,
      probably via env vars. That's a whole other topic.
    - Logging. FX is usually public information, so I assume it's safe to log here. We must be careful about logging the
      configuration or request headers (see the point above).

- **Logging.** Properly configurable levels + tracing per request.

- **Historical data?** I assume it's very out of scope and we don't persist any data, we're just a proxy.

- **Multiple providers?** I also consider the topic of potentially multiple providers out of scope for this assignment.
  That would imply, ideally, a common interface for such external providers, which we can then seamlessly combine with
  the common model, specific configuration and validation rules (e.g., some providers can be critical, others -- safe to
  skip). Or, in real world, not so seamlessly.

## Rates Service

- For the cache I would prefer a simple HashMap in a Ref, which will be updated by a background fiber in an infinite
  loop based on some configurable interval. More than enough for 72 pairs (both directions). In the real world it
  depends on how many currencies we support (there are not many fiat currencies, but there are thousands of
  cryptocurrencies, that's only counting the real world ones).

- We can also consider more specialized cache libraries (like caffeine), but here it's likely overkill.

- For the request we can either get each A->B and B->A pair, or just get A->B and derive B->A, which is a trivial
  inversion (although we need to be careful about precision). Given that we don't have any limit on the query string
  length in this assignment, in this case it seems easier to get all the pairs (also explicitly trusting the external
  server to make the inversion). We may reconsider it in real life cases.





