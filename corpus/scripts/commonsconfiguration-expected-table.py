#!/usr/bin/env python3
"""
The correction table of COMMONSCONFIGURATION.md: where the hints for commons-configuration 1.4 state something other
than what maddi computes from its source, and why. ComposeAnalysisHints.applyExpected reads the rows (`| pattern |
computed | expected | gap |`) and overwrites maddi's verdicts with the expected ones before it prints the hints.

Every correction below was checked against commons-configuration 1.4's source (tag CONFIGURATION_1_4); the hints that
result were checked against what its own test suite writes when it runs (COMMONSCONFIGURATION.md, "How the hints were
checked").

The hints state what commons-configuration's own code does. A getter of the Configuration interface stays "modifies":
a file-based configuration (PropertiesConfiguration, XMLConfiguration, ...) reloads its content inside getProperty when
a reloading strategy says the file changed, and every getter of the interface goes through getProperty.

Rows, in the order applyExpected reads them:
  - MEMBER rows `type#method`: the receiver of every method of that name in the type.
  - PARAMETER rows `type#method(ParamType)`: every parameter of that type in the matching methods.

USAGE
    python3 commonsconfiguration-expected-table.py
"""

P = 'org.apache.commons.configuration.'

WEB = ('reads one init parameter (or request parameter) of the servlet object it wraps and splits it at the list '
       'delimiter; the computed @Modified comes from the servlet API call')
SAX_HANDLER = ('parses the input with a SAX parser whose content handler is an inner class of this configuration; the '
               'handler\'s callbacks call setProperty / add nodes on this configuration. maddi does not count a '
               'modification of the enclosing object made by a method of an inner class, even when that method is '
               'called directly (maddi-mod#222: TestModificationByInnerClassMethod)')
WRAPPED_READER = ('wraps the reader in a PropertiesReader (a LineNumberReader) and reads every line through the '
                  'wrapper, which advances the reader it wraps. maddi does not carry a read through a subclass of a JDK '
                  'reader, whose constructor passes the reader to super(in), back to the wrapped reader '
                  '(maddi-mod#222: TestModificationThroughWrapperSubclass)')
WRAPPED_WRITER = ('wraps the writer in a PropertiesWriter (a FilterWriter) and writes every property through the '
                  'wrapper, which writes to the writer it wraps. maddi does not carry a write through a subclass of a JDK '
                  'writer, held in a local variable, back to the wrapped writer (maddi-mod#222: '
                  'TestModificationThroughWrapperSubclass)')
BEANUTILS = ('sets the bean\'s properties through commons-beanutils (BeanUtils.setProperty), which calls the bean\'s '
             'setters. commons-beanutils has no hints, and maddi assumes a library method without hints does not modify '
             'an argument declared Object (maddi-mod#222: TestLibraryObjectParameterModified)')

# (pattern, expected, gap); the first row stating a modification decides it
MEMBER_ROWS = [
    # getters computed as modifying that only read
    ('web.ServletConfiguration#getProperty', '@NotModified', WEB),
    ('web.ServletContextConfiguration#getProperty', '@NotModified', WEB),
    ('web.ServletFilterConfiguration#getProperty', '@NotModified', WEB),
    ('web.ServletRequestConfiguration#getProperty', '@NotModified', WEB),
    ('web.BaseWebConfiguration#containsKey', '@NotModified',
     'calls getProperty, which every web configuration implements by reading its servlet object'),
    ('web.BaseWebConfiguration#isEmpty', '@NotModified',
     'calls getKeys, which every web configuration implements by reading the parameter names of its servlet object'),
    ('XMLConfiguration#getRootElementName', '@NotModified',
     'returns the name of the DOM document\'s root element, or the stored name when there is no document'),
    ('ConfigurationFactory#getConfiguration', '@NotModified',
     'opens the configuration file, parses it with a new Digester into a new ConfigurationBuilder and returns the '
     'result; the factory\'s fields are only read'),
    # receivers computed as not modified that are written
    ('XMLPropertiesConfiguration#load', '@Modified', SAX_HANDLER),
    ('plist.XMLPropertyListConfiguration#load', '@Modified', SAX_HANDLER),
]

PARAMETER_ROWS = [
    ('PropertiesConfigurationLayout#load(java.io.Reader)', '@Modified', WRAPPED_READER),
    ('PropertiesConfigurationLayout#save(java.io.Writer)', '@Modified', WRAPPED_WRITER),
    ('beanutils.BeanHelper#initBean(java.lang.Object)', '@Modified', BEANUTILS),
    ('CombinedConfiguration#removeConfiguration(' + P + 'Configuration)', '@Modified',
     'finds the stored entry holding this same object (==) and calls removeConfigurationListener(this) on it, which '
     'removes an element from the argument\'s listener list. maddi does not count the write on the stored object as '
     'a write on the argument (maddi-mod#222: TestModificationOfArgumentFoundByIdentity)'),
    ('CompositeConfiguration#<init>(java.util.Collection)', '@Modified',
     'walks the collection with iterator() and calls addConfiguration on each element, which calls '
     'setThrowExceptionOnMissing on it: the elements are written. maddi does not count an element taken out by '
     'iterator().next() and then written as a modification of the collection (maddi-mod#222: '
     'TestModificationOfCollectionElements)'),
]


def main():
    print('| pattern | computed | expected | gap |')
    print('|---|---|---|---|')
    for pattern, expected, gap in MEMBER_ROWS + PARAMETER_ROWS:
        print(f'| `{P}{pattern}` | see the hint | {expected} | {gap} |')


if __name__ == '__main__':
    main()
