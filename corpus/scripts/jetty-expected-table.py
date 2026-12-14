#!/usr/bin/env python3
"""
The correction table of JETTY.md: where the hints for jetty-server and jetty-webapp 7.3.0 state something other than
what maddi computes from jetty's source, and why. ComposeAnalysisHints.applyExpected reads the rows (`| pattern |
computed | expected | gap |`) and overwrites maddi's verdicts with the expected ones before it prints the hints.

Every correction below was checked against jetty 7.3.0's source (tag jetty-7.3.0.v20110203); the hints that result
were checked against what jetty's own test suites (jetty-server, jetty-webapp, jetty-servlet, jetty-security) write
when they run (JETTY.md, "How the hints were checked").

The hints state what jetty's own code does. A method with an empty body keeps "does not modify" even when it exists to
be overridden: an override in the code that uses jetty is that code's own method.

Rows, in the order applyExpected reads them:
  - MEMBER rows `type#method`: the receiver of every method of that name in the type.
  - PARAMETER rows `type#method(ParamType)`: every parameter of that type in the matching methods.

USAGE
    python3 jetty-expected-table.py
"""

P = 'org.eclipse.jetty.'
SERVLET = 'javax.servlet.http.'

READS = 'only reads the receiver; the computed @Modified comes from a call that creates or reads another object'
READS_RESOURCE = ('looks the resource up under the base resource and returns a new Resource; the receiver is only '
                  'read')
SESSION_E = ('the session constructor, through super(request), asks the session id manager for a new id; that '
             'writes the request (an attribute holding the new id) and the id manager\'s random generator. maddi '
             'does not carry a modification made by a superclass constructor to the subclass constructor')
SESSION_F = ('calls ((SessionIf) session).getSession(), which returns the session itself, and writes it '
             '(access time, request count). maddi does not carry a modification of the result of an interface '
             'getter that returns `this` back to the object')
ARRAY_H = ('puts the argument into a new array and passes it to a setter that calls setServer on every element. '
           'maddi does not carry a modification of an array\'s elements back to an object placed in the array')
REFLECT_H = ('calls the visitor through Method.invoke(this, new Object[]{context, descriptor, node}); the visitors '
             '(StandardDescriptorProcessor.visit*) write the context and the descriptor. maddi does not carry a '
             'modification of an array\'s elements back to an object placed in the array')
ENDPOINT = ('writes the endpoint it is given (idle time, timestamps), and the connector holds that endpoint in its own '
            'collections (the connections set, the selector manager\'s endpoints): the connector\'s state changes. '
            'jetty\'s tests observe the write; maddi sees only the argument modified')
INHERITED_G = ('implemented by HttpBuffers (jetty-http), which AbstractConnector extends: it writes the buffer size '
               'field')

# (pattern, expected, gap); the first row stating a modification decides it
MEMBER_ROWS = [
    # getters computed as modifying that only read
    ('server.Request#getContentType', '@NotModified', 'reads the Content-Type header from the request fields'),
    ('server.Request#isSecure', '@NotModified',
     'asks the connector whether the connection is confidential; every implementation only reads'),
    ('server.Request#getPathTranslated', '@NotModified', READS),
    ('server.Request#getRealPath', '@NotModified', READS),
    ('server.Request#getRequestDispatcher', '@NotModified', 'returns a new Dispatcher; the receiver is only read'),
    ('server.Request#getServletName', '@NotModified', 'reads the name of the current servlet scope'),
    ('server.handler.ContextHandler#getResource', '@NotModified', READS_RESOURCE),
    ('server.handler.ContextHandler#getResourcePaths', '@NotModified', READS_RESOURCE),
    ('server.handler.ContextHandler.Context#getNamedDispatcher', '@NotModified', 'returns null'),
    ('server.handler.ContextHandler.Context#getRealPath', '@NotModified', READS_RESOURCE),
    ('server.handler.ContextHandler.Context#getRequestDispatcher', '@NotModified',
     'returns a new Dispatcher; the receiver is only read'),
    ('server.handler.ContextHandler.Context#getResource', '@NotModified', READS_RESOURCE),
    ('server.handler.ContextHandler.Context#getResourceAsStream', '@NotModified', READS_RESOURCE),
    ('server.handler.ContextHandler.Context#getResourcePaths', '@NotModified', READS_RESOURCE),
    ('server.handler.IPAccessHandler#isAddrUriAllowed', '@NotModified',
     'looks the address and path up in the white and black lists, writes nothing'),
    ('server.handler.ResourceHandler#getResource', '@NotModified', READS_RESOURCE),
    ('server.Connector#getLocalPort', '@NotModified', 'returns the port of the open server socket, or -1'),
    ('server.nio.BlockingChannelConnector#getLocalPort', '@NotModified',
     'returns the port of the open server socket, or -1'),
    ('webapp.WebAppClassLoader#getPermissions', '@NotModified',
     'returns the context\'s permissions, or the class loader\'s own'),
    ('webapp.WebAppContext#getResource', '@NotModified', READS_RESOURCE),
    ('webapp.WebAppContext#getWebInf', '@NotModified', READS_RESOURCE),
    ('webapp.WebAppContext.Context#getResource', '@NotModified', READS_RESOURCE),
    ('server.AbstractConnector#toString', '@NotModified', 'formats the class name, host and port'),
    # receivers computed as not modified that are written
    ('server.Connector#setRequestBufferSize', '@Modified', INHERITED_G),
    ('server.Connector#setRequestHeaderSize', '@Modified', INHERITED_G),
    ('server.Connector#setResponseBufferSize', '@Modified', INHERITED_G),
    ('server.Connector#setResponseHeaderSize', '@Modified', INHERITED_G),
] + [(t + '#' + m, '@Modified', ENDPOINT) for t, m in (
    ('server.Connector', 'customize'), ('server.Connector', 'persist'), ('server.AbstractConnector', 'customize'),
    ('server.AbstractConnector', 'persist'), ('server.bio.SocketConnector', 'customize'),
    ('server.nio.BlockingChannelConnector', 'customize'), ('server.nio.SelectChannelConnector', 'customize'),
    ('server.nio.SelectChannelConnector', 'persist'), ('server.ssl.SslSocketConnector', 'customize'),
    ('server.ssl.SslSelectChannelConnector', 'customize'))] + [
    ('server.session.AbstractSessionManager#newSession', '@Modified', SESSION_E),
    ('server.session.HashSessionManager#newSession', '@Modified', SESSION_E),
    ('server.session.JDBCSessionManager#newSession', '@Modified', SESSION_E),
]

PARAMETER_ROWS = [
    ('server.session.HashSessionIdManager#getNodeId(' + SERVLET + 'HttpServletRequest)', '@NotModified',
     'reads one request attribute; the computed @Modified comes from the servlet API, which has no hints here'),
    ('server.session.HashSessionIdManager#removeSession(' + SERVLET + 'HttpSession)', '@NotModified',
     'reads the session\'s id and removes the session from the id manager\'s map'),
    ('server.SessionManager#access(' + SERVLET + 'HttpSession)', '@Modified', SESSION_F),
    ('server.SessionManager#complete(' + SERVLET + 'HttpSession)', '@Modified', SESSION_F),
    ('server.session.AbstractSessionManager#access(' + SERVLET + 'HttpSession)', '@Modified', SESSION_F),
    ('server.session.AbstractSessionManager#complete(' + SERVLET + 'HttpSession)', '@Modified', SESSION_F),
    ('server.session.AbstractSessionManager#removeSession(' + SERVLET + 'HttpSession)', '@Modified',
     SESSION_F + '; it also invalidates the session and calls the session listeners with it'),
    ('server.SessionManager#newHttpSession(' + SERVLET + 'HttpServletRequest)', '@Modified', SESSION_E),
    ('server.session.AbstractSessionManager#newHttpSession(' + SERVLET + 'HttpServletRequest)', '@Modified',
     SESSION_E),
    ('server.session.AbstractSessionManager#newSession(' + SERVLET + 'HttpServletRequest)', '@Modified', SESSION_E),
    ('server.session.HashSessionManager#newSession(' + SERVLET + 'HttpServletRequest)', '@Modified', SESSION_E),
    ('server.session.JDBCSessionManager#newSession(' + SERVLET + 'HttpServletRequest)', '@Modified', SESSION_E),
    ('server.Server#addConnector(' + P + 'server.Connector)', '@Modified', ARRAY_H),
    ('server.handler.HandlerCollection#addHandler(' + P + 'server.Handler)', '@Modified', ARRAY_H),
    ('webapp.DescriptorProcessor#process(' + P + 'webapp.WebAppContext)', '@Modified', REFLECT_H),
    ('webapp.DescriptorProcessor#process(' + P + 'webapp.Descriptor)', '@Modified', REFLECT_H),
    ('webapp.IterativeDescriptorProcessor#process(' + P + 'webapp.WebAppContext)', '@Modified', REFLECT_H),
    ('webapp.IterativeDescriptorProcessor#process(' + P + 'webapp.Descriptor)', '@Modified', REFLECT_H),
    ('webapp.IterativeDescriptorProcessor#visit(' + P + 'webapp.WebAppContext)', '@Modified', REFLECT_H),
    ('webapp.IterativeDescriptorProcessor#visit(' + P + 'webapp.Descriptor)', '@Modified', REFLECT_H),
]


def main():
    print('| pattern | computed | expected | gap |')
    print('|---|---|---|---|')
    for pattern, expected, gap in MEMBER_ROWS + PARAMETER_ROWS:
        print(f'| `{P}{pattern}` | see the hint | {expected} | {gap} |')


if __name__ == '__main__':
    main()
