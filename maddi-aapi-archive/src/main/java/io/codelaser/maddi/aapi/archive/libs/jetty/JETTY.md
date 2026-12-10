# jetty-server and jetty-webapp 7.3.0: analysis hints

Status: 2026-12-10. Covers the hint files next to this report and their compiled results in
`src/main/resources/.../analyzedPackageFiles/libs/jetty`, which are packed into `libs.jar`: every maddi run loads
them. They describe jetty 7.3.0.v20110203: the packages `org.eclipse.jetty.server.*` and `org.eclipse.jetty.webapp.*`.
The jetty modules these build on (util, io, http, continuation, security, servlet, xml, jmx) have no hints.

## What the hints state

For every public method of jetty-server and jetty-webapp: whether it modifies its receiver, and each of its
parameters. They are maddi's verdicts computed from jetty's source, with 60 corrections where that computation is
wrong (the table at the end, one reason per row).

The hints state what jetty's own code does. A method with an empty body that exists to be overridden, such as
`ConnectHandler.handleAuthentication(request, response, address)` (`return true;`), keeps "does not modify": an
override in a project that uses jetty is that project's own method. maddi does not yet carry such an override to the
calls that go through jetty's type (maddi-mod: `TestOverrideOfLibraryMethodModifies`).

## Why the hints need corrections: what maddi computes on jetty's source

The source run (`TestJetty`, see Regenerating) analyses jetty-server and jetty-webapp together with the eight jetty
modules they build on. Two kinds of error, corrected by the table:

**"Does not modify" where jetty's code modifies** (35 rows, the unsafe direction). Each comes from a gap in maddi,
pinned by a failing test in maddi-mod:

| cause | where in jetty | maddi-mod test |
|---|---|---|
| E: a constructor passes its argument to `super(...)`, the superclass constructor writes it | `HashSessionManager.newSession(request)`, `AbstractSessionManager.newHttpSession(request)`: the session id manager stores the new id in a request attribute | `TestSuperConstructorArgumentModified` |
| F: an argument written through an interface getter that returns the object itself | `AbstractSessionManager.access`, `complete`, `removeSession`: `((SessionIf) session).getSession().access(now)` | `TestModifiedThroughSelfReturningGetter` |
| G: an interface method implemented by a method inherited from a class in another jetty module | `Connector.setRequestBufferSize` and its three siblings, implemented by jetty-http's `HttpBuffers` | not reproduced in isolation |
| H: an object put into a new array whose elements are then written | `Server.addConnector`, `HandlerCollection.addHandler` (`setServer` on each element); `IterativeDescriptorProcessor.process` and `visit` (`Method.invoke(this, new Object[]{context, descriptor, node})`) | `TestModificationThroughArrayElements` |
| the connector holds the endpoint it writes | `customize` and `persist` of every connector: the endpoint is in the connector's own collections | none: maddi sees only the argument modified |

**"Modifies" where jetty's code only reads** (25 rows, the safe direction, corrected only where the source shows
reads alone). Most come from calls into code with no hints (the servlet API) or into the JDK (`ServerSocketChannel.socket()`).
Getters that fill a field on first use (`getTimeStampBuffer`, `getSslContext`, `getWar`, `getStylesheet`) keep
"modifies", as do the session getters (`HashedSession.isNotAvailable()` reloads an idle session from disk) and the
authentication getters (they run deferred authentication).

## How the hints were checked

Besides reading jetty's source for every row: jetty's own test suites of jetty-server (283 tests), jetty-webapp (19),
jetty-servlet (18) and jetty-security (14) were run with every write recorded: for each method, whether the receiver
or an argument, or an object reachable from them, was written during the call. A write proves the target modified;
no write proves nothing. 46 jetty-server tests fail with and without the recording: the SSL tests, whose handshake
JDK 27 refuses, and one abstract test class. Compared with the recorded writes, for jetty-server and jetty-webapp:

| | maddi, from the source | the hints |
|---|---|---|
| "not modified", and the tests reached it | 548 | 400 |
| ... of which a write was seen | 13 | 0 |
| "modified", and the tests reached it | 532 | 354 |
| ... of which a write was seen | 392 | 289 |

The hints cover fewer methods than the source run: public methods only. The 65 "modified" in the hints with no write
seen were read in the source: they are `handle` chains that pass the request on to other handlers, lazy getters,
methods whose write depends on configuration the tests leave off (statistics), and implementations of an interface
method stated modifying because other implementations write.

`TestJettyHints` (maddi-mod) analyses a project calling jetty through the corrections.

## Hand edits: independence of parameters

Analysing jetty's source, maddi links the result of a method to an argument it returns. The composed hints do not
carry that link: the hint printer writes `@Independent(dependentReturnValue = true)` only from a value that the
analysis of source code never fills (maddi-mod#222, `TestReturnedArgumentModified`). A project calling such a method
and writing into the result would then be computed as leaving its own argument unmodified.

`corpus/scripts/independence-hint-edits.py` (maddi) adds the annotation to the composed hint files. For jetty:

| method | annotation on the parameter | what it returns |
|---|---|---|
| `Request.getRequest(HttpServletRequest request)` (static) | `dependentReturnValue = true` | `request` itself when it is a `Request` |
| `Ordering.order(List<Resource> jars)`, and its implementations `AbsoluteOrdering` and `RelativeOrdering` | `hcReturnValue = true`, replacing `absent = true` | a new list holding the `Resource` objects of `jars`; `RelativeOrdering` also keeps them in its own lists, not `jars` itself |

How the list was made: a scan of every public method of jetty-server and jetty-webapp whose return expression reaches
a parameter (directly, through a local variable, a cast, a conditional or another method), leaving out return types
the hints state immutable; 14 methods, each read in the source. The others return a new object (a cookie, a session, a
`File`, an input stream), or look up a map with the argument as key. `HashSessionManager.restoreSession(is, session)`
returns `session`, but has no hint: its parameter type `HashedSession` is not public.

Checked by `TestJettyHints`, method `handled`: `Request.getRequest(r).setHandled(true)` modifies `r`; without the
edit it comes out unmodified. Writing into an element of the list `order` returns still comes out unmodified, a maddi
bug pinned by `TestResultOfReturnedArgumentWritten` (maddi-mod#222).

A second kind of edit: `MetaData.addDiscoveredAnnotations(Resource resource, List<DiscoveredAnnotation> annotations)`
does `_webFragmentAnnotations.put(resource, new ArrayList<DiscoveredAnnotation>(annotations))`. The receiver keeps
the `DiscoveredAnnotation` objects of the caller's list, so `annotations` is stated `@Independent(hc = true)` instead
of the computed `@Independent`. maddi computes "independent" for a copy put into a map (maddi-mod#222,
`TestCopiedListElementsShared`); a copy assigned to a field, or `addAll` into a field's list, it computes right. A
scan of jetty-server, jetty-webapp, commons-configuration and joda-time for an argument copied into a new collection
found this case only.

## Regenerating

1. Source: `git clone --depth 1 --branch jetty-7.3.0.v20110203 https://github.com/jetty/jetty.project.git
   <test-oss>/jetty-7.3.0`. No build is needed for the source run.
2. Source run: `TEST_OSS_ROOT=<test-oss> JETTY_RESULTS_DIR=<results> ./gradlew :maddi-run-analysis:slowTest
   --tests '*openjdkmain.TestJetty'` (maddi-mod) writes `<results>/7.3.0`; about 2 minutes.
3. `python3 corpus/scripts/jetty-expected-table.py > <table>` (maddi); paste its rows over the table below.
4. `./gradlew :maddi-aapi-parser:composeAnalysisHints`
   `-Pmaddi.compose.anchor=org.eclipse.jetty.server.Server,org.eclipse.jetty.webapp.WebAppContext,org.eclipse.jetty.util.Loader,org.eclipse.jetty.io.Buffer,org.eclipse.jetty.http.HttpFields,org.eclipse.jetty.continuation.Continuation,org.eclipse.jetty.security.SecurityHandler,org.eclipse.jetty.servlet.ServletHandler,org.eclipse.jetty.xml.XmlParser,org.eclipse.jetty.jmx.ObjectMBean,javax.servlet.Servlet`
   `-Pmaddi.compose.packages=org.eclipse.jetty`
   `-Pmaddi.compose.exclude=org.eclipse.jetty.util,org.eclipse.jetty.io,org.eclipse.jetty.http,org.eclipse.jetty.continuation,org.eclipse.jetty.security,org.eclipse.jetty.servlet,org.eclipse.jetty.xml,org.eclipse.jetty.jmx`
   `-Pmaddi.compose.target=io.codelaser.maddi.aapi.archive.libs.jetty`
   `-Pmaddi.compose.out=<tmp> -Pmaddi.compose.preload=<results>/7.3.0 -Pmaddi.compose.notes=<table>`,
   then copy the `*.java` here.
5. `python3 corpus/scripts/independence-hint-edits.py maddi-aapi-archive/src/main/java/io/codelaser/maddi/aapi/archive/libs`
   (maddi): the hand edits of §Hand edits.
6. `:maddi-aapi-parser:compileAnalysisHints`, then `TestJettyHints` (maddi-modification-analyzer).

Registries: `compileOnly` of jetty-webapp (without its servlet 2.5 API: javax.servlet-api 4.0.1 holds its types) and
jetty-jmx in `maddi-aapi-archive`, on the class path through the existing `--add-reads` (jetty 7 jars name no module);
the same as `testImplementation` in `maddi-aapi-parser`; `CompileAnalysisHints.LIBRARIES` plus its inspector factory;
`LoadAnalysisResults.ANALYZED_RESULTS`.

## The EXPECTED table

Member rows `type#method` set the receiver of every method of that name in the type; parameter rows
`type#method(ParamType)` every parameter of that type. "see the hint": the hint's comment carries what was computed.

| pattern | computed | expected | gap |
|---|---|---|---|
| `org.eclipse.jetty.server.Request#getContentType` | see the hint | @NotModified | reads the Content-Type header from the request fields |
| `org.eclipse.jetty.server.Request#isSecure` | see the hint | @NotModified | asks the connector whether the connection is confidential; every implementation only reads |
| `org.eclipse.jetty.server.Request#getPathTranslated` | see the hint | @NotModified | only reads the receiver; the computed @Modified comes from a call that creates or reads another object |
| `org.eclipse.jetty.server.Request#getRealPath` | see the hint | @NotModified | only reads the receiver; the computed @Modified comes from a call that creates or reads another object |
| `org.eclipse.jetty.server.Request#getRequestDispatcher` | see the hint | @NotModified | returns a new Dispatcher; the receiver is only read |
| `org.eclipse.jetty.server.Request#getServletName` | see the hint | @NotModified | reads the name of the current servlet scope |
| `org.eclipse.jetty.server.handler.ContextHandler#getResource` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.handler.ContextHandler#getResourcePaths` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.handler.ContextHandler.Context#getNamedDispatcher` | see the hint | @NotModified | returns null |
| `org.eclipse.jetty.server.handler.ContextHandler.Context#getRealPath` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.handler.ContextHandler.Context#getRequestDispatcher` | see the hint | @NotModified | returns a new Dispatcher; the receiver is only read |
| `org.eclipse.jetty.server.handler.ContextHandler.Context#getResource` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.handler.ContextHandler.Context#getResourceAsStream` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.handler.ContextHandler.Context#getResourcePaths` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.handler.IPAccessHandler#isAddrUriAllowed` | see the hint | @NotModified | looks the address and path up in the white and black lists, writes nothing |
| `org.eclipse.jetty.server.handler.ResourceHandler#getResource` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.Connector#getLocalPort` | see the hint | @NotModified | returns the port of the open server socket, or -1 |
| `org.eclipse.jetty.server.nio.BlockingChannelConnector#getLocalPort` | see the hint | @NotModified | returns the port of the open server socket, or -1 |
| `org.eclipse.jetty.webapp.WebAppClassLoader#getPermissions` | see the hint | @NotModified | returns the context's permissions, or the class loader's own |
| `org.eclipse.jetty.webapp.WebAppContext#getResource` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.webapp.WebAppContext#getWebInf` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.webapp.WebAppContext.Context#getResource` | see the hint | @NotModified | looks the resource up under the base resource and returns a new Resource; the receiver is only read |
| `org.eclipse.jetty.server.AbstractConnector#toString` | see the hint | @NotModified | formats the class name, host and port |
| `org.eclipse.jetty.server.Connector#setRequestBufferSize` | see the hint | @Modified | implemented by HttpBuffers (jetty-http), which AbstractConnector extends: it writes the buffer size field |
| `org.eclipse.jetty.server.Connector#setRequestHeaderSize` | see the hint | @Modified | implemented by HttpBuffers (jetty-http), which AbstractConnector extends: it writes the buffer size field |
| `org.eclipse.jetty.server.Connector#setResponseBufferSize` | see the hint | @Modified | implemented by HttpBuffers (jetty-http), which AbstractConnector extends: it writes the buffer size field |
| `org.eclipse.jetty.server.Connector#setResponseHeaderSize` | see the hint | @Modified | implemented by HttpBuffers (jetty-http), which AbstractConnector extends: it writes the buffer size field |
| `org.eclipse.jetty.server.Connector#customize` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.Connector#persist` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.AbstractConnector#customize` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.AbstractConnector#persist` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.bio.SocketConnector#customize` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.nio.BlockingChannelConnector#customize` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.nio.SelectChannelConnector#customize` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.nio.SelectChannelConnector#persist` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.ssl.SslSocketConnector#customize` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.ssl.SslSelectChannelConnector#customize` | see the hint | @Modified | writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own collections (the connections set, the selector manager's endpoints): the connector's state changes. jetty's tests observe the write; maddi sees only the argument modified |
| `org.eclipse.jetty.server.session.AbstractSessionManager#newSession` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.session.HashSessionManager#newSession` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.session.JDBCSessionManager#newSession` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.session.HashSessionIdManager#getNodeId(javax.servlet.http.HttpServletRequest)` | see the hint | @NotModified | reads one request attribute; the computed @Modified comes from the servlet API, which has no hints here |
| `org.eclipse.jetty.server.session.HashSessionIdManager#removeSession(javax.servlet.http.HttpSession)` | see the hint | @NotModified | reads the session's id and removes the session from the id manager's map |
| `org.eclipse.jetty.server.SessionManager#access(javax.servlet.http.HttpSession)` | see the hint | @Modified | calls ((SessionIf) session).getSession(), which returns the session itself, and writes it (access time, request count). maddi does not carry a modification of the result of an interface getter that returns `this` back to the object |
| `org.eclipse.jetty.server.SessionManager#complete(javax.servlet.http.HttpSession)` | see the hint | @Modified | calls ((SessionIf) session).getSession(), which returns the session itself, and writes it (access time, request count). maddi does not carry a modification of the result of an interface getter that returns `this` back to the object |
| `org.eclipse.jetty.server.session.AbstractSessionManager#access(javax.servlet.http.HttpSession)` | see the hint | @Modified | calls ((SessionIf) session).getSession(), which returns the session itself, and writes it (access time, request count). maddi does not carry a modification of the result of an interface getter that returns `this` back to the object |
| `org.eclipse.jetty.server.session.AbstractSessionManager#complete(javax.servlet.http.HttpSession)` | see the hint | @Modified | calls ((SessionIf) session).getSession(), which returns the session itself, and writes it (access time, request count). maddi does not carry a modification of the result of an interface getter that returns `this` back to the object |
| `org.eclipse.jetty.server.session.AbstractSessionManager#removeSession(javax.servlet.http.HttpSession)` | see the hint | @Modified | calls ((SessionIf) session).getSession(), which returns the session itself, and writes it (access time, request count). maddi does not carry a modification of the result of an interface getter that returns `this` back to the object; it also invalidates the session and calls the session listeners with it |
| `org.eclipse.jetty.server.SessionManager#newHttpSession(javax.servlet.http.HttpServletRequest)` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.session.AbstractSessionManager#newHttpSession(javax.servlet.http.HttpServletRequest)` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.session.AbstractSessionManager#newSession(javax.servlet.http.HttpServletRequest)` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.session.HashSessionManager#newSession(javax.servlet.http.HttpServletRequest)` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.session.JDBCSessionManager#newSession(javax.servlet.http.HttpServletRequest)` | see the hint | @Modified | the session constructor, through super(request), asks the session id manager for a new id; that writes the request (an attribute holding the new id) and the id manager's random generator. maddi does not carry a modification made by a superclass constructor to the subclass constructor |
| `org.eclipse.jetty.server.Server#addConnector(org.eclipse.jetty.server.Connector)` | see the hint | @Modified | puts the argument into a new array and passes it to a setter that calls setServer on every element. maddi does not carry a modification of an array's elements back to an object placed in the array |
| `org.eclipse.jetty.server.handler.HandlerCollection#addHandler(org.eclipse.jetty.server.Handler)` | see the hint | @Modified | puts the argument into a new array and passes it to a setter that calls setServer on every element. maddi does not carry a modification of an array's elements back to an object placed in the array |
| `org.eclipse.jetty.webapp.DescriptorProcessor#process(org.eclipse.jetty.webapp.WebAppContext)` | see the hint | @Modified | calls the visitor through Method.invoke(this, new Object[]{context, descriptor, node}); the visitors (StandardDescriptorProcessor.visit*) write the context and the descriptor. maddi does not carry a modification of an array's elements back to an object placed in the array |
| `org.eclipse.jetty.webapp.DescriptorProcessor#process(org.eclipse.jetty.webapp.Descriptor)` | see the hint | @Modified | calls the visitor through Method.invoke(this, new Object[]{context, descriptor, node}); the visitors (StandardDescriptorProcessor.visit*) write the context and the descriptor. maddi does not carry a modification of an array's elements back to an object placed in the array |
| `org.eclipse.jetty.webapp.IterativeDescriptorProcessor#process(org.eclipse.jetty.webapp.WebAppContext)` | see the hint | @Modified | calls the visitor through Method.invoke(this, new Object[]{context, descriptor, node}); the visitors (StandardDescriptorProcessor.visit*) write the context and the descriptor. maddi does not carry a modification of an array's elements back to an object placed in the array |
| `org.eclipse.jetty.webapp.IterativeDescriptorProcessor#process(org.eclipse.jetty.webapp.Descriptor)` | see the hint | @Modified | calls the visitor through Method.invoke(this, new Object[]{context, descriptor, node}); the visitors (StandardDescriptorProcessor.visit*) write the context and the descriptor. maddi does not carry a modification of an array's elements back to an object placed in the array |
| `org.eclipse.jetty.webapp.IterativeDescriptorProcessor#visit(org.eclipse.jetty.webapp.WebAppContext)` | see the hint | @Modified | calls the visitor through Method.invoke(this, new Object[]{context, descriptor, node}); the visitors (StandardDescriptorProcessor.visit*) write the context and the descriptor. maddi does not carry a modification of an array's elements back to an object placed in the array |
| `org.eclipse.jetty.webapp.IterativeDescriptorProcessor#visit(org.eclipse.jetty.webapp.Descriptor)` | see the hint | @Modified | calls the visitor through Method.invoke(this, new Object[]{context, descriptor, node}); the visitors (StandardDescriptorProcessor.visit*) write the context and the descriptor. maddi does not carry a modification of an array's elements back to an object placed in the array |
