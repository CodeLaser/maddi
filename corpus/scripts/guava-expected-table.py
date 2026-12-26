#!/usr/bin/env python3
"""
The EXPECTED table of GUAVA.md, for the public types of com.google.common.collect (Guava's collections).

Prints markdown rows `| `pattern` | computed | expected | gap |` that ComposeAnalysisHints.applyExpected reads, as
ec-expected-table.py does for Eclipse Collections: the hints state what Guava MEANS (an ImmutableList is an immutable
container with hidden content, its Builder a mutable container, Lists a utility class, a Range a value), with the
computed verdict kept in a comment.

Rows are explicit (Guava's names do not fall into package families as Eclipse Collections' do); the first
matching row wins, so the nested Builders come before their Immutable* owners' prefix rows. Member rows
(`type#method`) state receiver modification where the computed verdict contradicts the method's name on a mutable
or interface type: a mutator (add, put, clear, ...) computed @NotModified, a pure query (size, contains, ...)
computed @Modified. The view rows (STATIC_VIEWS, INSTANCE_VIEWS), and what else is judged by hand (TYPES, READS, READ_ARGUMENTS,
...), are printed after the others, so that a regeneration keeps them; '--views' prints them alone, without a source run.

USAGE
    python3 guava-expected-table.py <analysis-results-dir> [<guava/src/com/google/common/collect>]
        the first is a SOURCE run of guava (--analysis-results-dir); the second, the corpus's source directory of
        the package, restricts the scope to its PUBLIC types (top-level and nested), which is what the jar-composed
        hints carry. Without it every written type of the package is in scope, package-private ones included.
"""
import glob
import json
import os
import re
import sys
from collections import Counter

MUTATORS = {'add', 'addAll', 'put', 'putAll', 'remove', 'removeAll', 'removeIf', 'retainAll', 'clear', 'set',
            'push', 'pop', 'poll', 'offer', 'offerFirst', 'offerLast', 'pollFirst', 'pollLast', 'removeFirst',
            'removeLast', 'addFirst', 'addLast', 'setCount', 'replaceValues', 'forcePut', 'putCoalescing',
            'merge', 'compute', 'computeIfAbsent', 'computeIfPresent', 'replace', 'replaceAll', 'sort'}
QUERIES = {'size', 'isEmpty', 'contains', 'containsAll', 'containsKey', 'containsValue', 'containsEntry',
           'containsRow', 'containsColumn', 'get', 'count', 'toString', 'hashCode', 'equals', 'toArray',
           'indexOf', 'lastIndexOf', 'asList', 'asMap', 'keySet', 'keys', 'values', 'entries', 'entrySet',
           'elementSet', 'rowMap', 'columnMap', 'rowKeySet', 'columnKeySet', 'cellSet', 'row', 'column',
           'peek', 'first', 'last', 'element', 'span', 'encloses', 'enclosesAll', 'intersects', 'subRangeSet',
           'asRanges', 'asDescendingSetOfRanges', 'complement', 'rangeContaining', 'inverse', 'stream',
           'iterator', 'listIterator', 'spliterator', 'reverse', 'subList', 'headSet', 'tailSet', 'subSet',
           'headMap', 'tailMap', 'subMap', 'descendingMap', 'descendingSet', 'descendingIterator',
           'firstKey', 'lastKey', 'comparator', 'lowerBound', 'upperBound', 'hasLowerBound', 'hasUpperBound',
           'lowerBoundType', 'upperBoundType', 'lowerEndpoint', 'upperEndpoint', 'isConnected', 'gap', 'canonical',
           # maddi#216 census: an iteration, and the JDK's queries
           'forEach', 'forEachEntry', 'getOrDefault'}
# an iterator's own queries: Iterator types are otherwise left out of the M2 rows (their next() consumes)
ITERATOR_QUERIES = {'hasNext', 'hasPrevious', 'nextIndex', 'previousIndex'}

PKG = 'com.google.common.collect'
IMM = {0: 'mutable', 1: '@FinalFields', 2: '@Immutable(hc = true)', 3: '@Immutable'}
IND = {0: '@Dependent', 1: '@Independent(hc = true)', 2: '@Independent'}

HC_CONTAINER = '@ImmutableContainer(hc = true) @Independent(hc = true)'
VALUE = '@Immutable(hc = true)'
MUTABLE_CONTAINER = '@Container'
UTILITY = '@UtilityClass'

# final classes of static methods with a private constructor
UTILITIES = ['Collections2', 'Comparators', 'Interners', 'Iterables', 'Iterators', 'Lists', 'Maps', 'MoreCollectors',
             'Multimaps', 'Multisets', 'ObjectArrays', 'Queues', 'Sets', 'Streams', 'Tables']
# values: no identity of their own, immutable, hidden content in the type parameter
VALUES = ['Range', 'ComparisonChain', 'DiscreteDomain', 'BoundType', 'ImmutableRangeSet', 'ImmutableRangeMap',
          'MapDifference', 'SortedMapDifference']
# the mutable collections, by name
MUTABLE = ['ArrayListMultimap', 'ArrayTable', 'ConcurrentHashMultiset', 'EnumBiMap', 'EnumHashBiMap',
           'EnumMultiset', 'EvictingQueue', 'HashBasedTable', 'HashBiMap', 'HashMultimap', 'HashMultiset',
           'LinkedHashMultimap', 'LinkedHashMultiset', 'LinkedListMultimap', 'MinMaxPriorityQueue',
           'MutableClassToInstanceMap', 'TreeBasedTable', 'TreeMultimap', 'TreeMultiset', 'TreeRangeMap',
           'TreeRangeSet']
# the collection interfaces: a contract with mutators, shared by mutable and immutable implementations
INTERFACES = ['BiMap', 'ClassToInstanceMap', 'ListMultimap', 'Multimap', 'Multiset', 'RangeMap', 'RangeSet',
              'RowSortedTable', 'SetMultimap', 'SortedMultiset', 'SortedSetMultimap', 'Table']


# Views (CodeLaser/maddi#265), judged from Guava's documentation, not computed: the call changes nothing, a modification
# through the result reaches the argument. Not here: copies, unmodifiable and read-only results (Sets.union, powerSet,
# unmodifiable*, Iterables.partition), and overloads that return their immutable argument itself.
JU, JL = 'java.util.', 'java.lang.'
MAPS = [JU + 'Map', JU + 'SortedMap', JU + 'NavigableMap']
ITERABLES = [JL + 'Iterable', JL + 'Iterable[]']
ITERATORS = [JU + 'Iterator', JU + 'Iterator[]']


def multimaps(names):
    return [PKG + '.' + n for n in names.split()]


STATIC_VIEWS = {
    'Collections2': [('filter transform', [JU + 'Collection'])],
    'FluentIterable': [('from', [JL + 'Iterable']), ('concat', ITERABLES)],
    'Iterables': [('cycle filter transform skip limit', [JL + 'Iterable']), ('concat', ITERABLES)],
    'Iterators': [('transform filter limit partition paddedPartition consumingIterator asEnumeration '
                   'peekingIterator unmodifiableIterator', [JU + 'Iterator']), ('concat', ITERATORS),
                  ('cycle', [JL + 'Iterable']), ('forEnumeration', [JU + 'Enumeration'])],
    'Lists': [('transform reverse partition', [JU + 'List'])],
    'Maps': [('asMap', [JU + 'Set', JU + 'SortedSet', JU + 'NavigableSet']),
             ('filterKeys filterValues filterEntries', MAPS + [PKG + '.BiMap']),
             ('transformValues transformEntries', MAPS), ('synchronizedBiMap', [PKG + '.BiMap']),
             ('synchronizedNavigableMap subMap', [JU + 'NavigableMap'])],
    'Multimaps': [('asMap', multimaps('Multimap ListMultimap SetMultimap SortedSetMultimap')),
                  ('filterKeys', multimaps('Multimap ListMultimap SetMultimap')),
                  ('filterValues filterEntries', multimaps('Multimap SetMultimap')),
                  ('transformValues transformEntries', multimaps('Multimap ListMultimap')),
                  ('synchronizedMultimap', multimaps('Multimap')),
                  ('synchronizedListMultimap', multimaps('ListMultimap')),
                  ('synchronizedSetMultimap', multimaps('SetMultimap')),
                  ('synchronizedSortedSetMultimap', multimaps('SortedSetMultimap')),
                  ('forMap newMultimap newListMultimap newSetMultimap newSortedSetMultimap', [JU + 'Map'])],
    'Multisets': [('filter', [PKG + '.Multiset'])],
    'Queues': [('synchronizedQueue', [JU + 'Queue']), ('synchronizedDeque', [JU + 'Deque'])],
    'Sets': [('filter', [JU + 'Set', JU + 'SortedSet', JU + 'NavigableSet']), ('newSetFromMap', [JU + 'Map']),
             ('subSet synchronizedNavigableSet', [JU + 'NavigableSet'])],
    'Tables': [('transpose transformValues synchronizedTable', [PKG + '.Table']), ('newCustomTable', [JU + 'Map'])],
}
# the methods each type declares; what it inherits follows its supertype
INSTANCE_VIEWS = {
    'ArrayTable': 'cellSet column columnKeySet columnMap row rowKeySet rowMap values',
    'BiMap': 'inverse values',
    'FluentIterable': 'append cycle filter limit skip transform transformAndConcat',
    'ForwardingList': 'subList',
    'ForwardingListMultimap': 'get',
    'ForwardingMap': 'entrySet keySet values',
    'ForwardingMultimap': 'asMap entries get keySet keys values',
    'ForwardingMultiset': 'elementSet entrySet',
    'ForwardingNavigableMap': 'descendingKeySet descendingMap headMap navigableKeySet subMap tailMap',
    'ForwardingNavigableSet': 'descendingSet headSet subSet tailSet',
    'ForwardingSetMultimap': 'entries get',
    'ForwardingSortedMap': 'headMap subMap tailMap',
    'ForwardingSortedMultiset': 'descendingMultiset elementSet headMultiset subMultiset tailMultiset',
    'ForwardingSortedSet': 'headSet subSet tailSet',
    'ForwardingSortedSetMultimap': 'get',
    'ForwardingTable': 'cellSet column columnKeySet columnMap row rowKeySet rowMap values',
    'HashBiMap': 'inverse keySet values',
    'LinkedHashMultimap': 'entries keySet values',
    'LinkedListMultimap': 'entries get values',
    'ListMultimap': 'asMap get',
    'Multimap': 'asMap entries get keySet keys values',
    'Multiset': 'elementSet entrySet',
    'MutableClassToInstanceMap': 'entrySet',
    'RangeMap': 'subRangeMap',
    'RangeSet': 'complement subRangeSet',
    'RowSortedTable': 'rowKeySet rowMap',
    'SetMultimap': 'asMap entries get',
    'SortedMultiset': 'descendingMultiset elementSet entrySet headMultiset subMultiset tailMultiset',
    'SortedSetMultimap': 'asMap get',
    'Table': 'cellSet column columnKeySet columnMap row rowKeySet rowMap values',
    'TreeBasedTable': 'row',
    'TreeMultimap': 'asMap get keySet',
    'TreeMultiset': 'headMultiset tailMultiset',
    'TreeRangeMap': 'subRangeMap',
    'TreeRangeSet': 'complement subRangeSet',
}
# an object's own iterators, as in the JDK's hints: only the methods named reach the object. Not a view (V2): next()
# modifies the iterator, and every loop would modify the object. The Immutable* types' iterators have no remove()
REMOVE = 'except = "remove"'
LIST_ITERATOR = 'except = {"remove", "set", "add"}'
OWN_ITERATORS = {
    **{t: ('iterator', REMOVE) for t in ('ConcurrentHashMultiset', 'EnumMultiset', 'ForwardingCollection',
                                         'MinMaxPriorityQueue', 'Multiset', 'SortedMultiset', 'TreeMultiset')},
    **{t: ('descendingIterator', REMOVE) for t in ('ForwardingDeque', 'ForwardingNavigableSet')},
    'ForwardingList': ('listIterator', LIST_ITERATOR),
}
# the terminal operations of FluentIterable read; now that from(list) shares list's modification, it matters
FLUENT_READS = 'toList toMultiset toSet toSortedSet'
# a comparison reads (decided on CodeLaser/maddi#280): the engine says it modifies, because Ordering.onResultOf calls a
# Function that may do anything. As the JDK's Comparator.compare. max(Iterator) and min(Iterator) consume the iterator
COMPARISONS = {  # the types of the parameters compared; '?' is a type parameter
    'compare': ['?'], 'isOrdered': [JL + 'Iterable'], 'isStrictlyOrdered': [JL + 'Iterable'],
    'max': ['?', '?[]', JL + 'Iterable'], 'min': ['?', '?[]', JL + 'Iterable']}

# types judged by hand: the computed verdict of the type follows a member that a row below corrects
TYPES = {
    'ContiguousSet': (HC_CONTAINER, 'an ImmutableSortedSet'),
    'ForwardingQueue': ('@FinalFields @Dependent @Container', 'as the other Forwarding* collections'),
    'Interner': ('@FinalFields @Independent(hc = true) @Container', 'stores its arguments, never modifies them'),
    'MapMaker': ('@Container @Independent', 'a builder: the map it makes is new'),
    'Maps.EntryTransformer': ('@ImmutableContainer(hc = true) @Independent', 'a function without side effects'),
    'MinMaxPriorityQueue.Builder': (MUTABLE_CONTAINER, 'a builder: mutable, never modifies its arguments'),
    'Ordering': (VALUE, 'a comparator without state of its own'),
    'Table.Cell': (HC_CONTAINER, 'its getters read'),
}
# queries whose names are not in QUERIES, or whose types are left out of the computed rows
READS = {
    'ArrayTable': 'at', 'ClassToInstanceMap': 'getInstance', 'EvictingQueue': 'remainingCapacity',
    'FluentIterable': 'toSortedList', 'ForwardingBlockingDeque': 'remainingCapacity',
    'ForwardingNavigableMap': 'firstEntry', 'ImmutableListMultimap.Builder': 'build',
    'ImmutableMultimap.Builder': 'build', 'ImmutableSetMultimap.Builder': 'build',
    'MinMaxPriorityQueue': 'peekLast', 'RangeMap': 'asDescendingMapOfRanges getEntry',
}
# arguments that are read, or kept, but not modified (CodeLaser/maddi#280). The engine says modified, mostly because a
# filtered collection hands them to a Predicate, or a comparison to a Function, that may do anything; Guava asks both to
# have no side effects. Not here, because they do consume their argument: Streams.concat, Iterators.mergeSorted
OBJECT, ITERABLE, COLLECTION, MAP, SET = JL + 'Object', JL + 'Iterable', JU + 'Collection', JU + 'Map', JU + 'Set'
MULTIMAP, MULTISET, RANGE = PKG + '.Multimap', PKG + '.Multiset', PKG + '.Range'
READ_ARGUMENTS = {
    'FluentIterable': [('toSortedSet', JU + 'Comparator')],
    'ForwardingCollection': [('add', '?'), ('contains remove', OBJECT), ('addAll removeAll retainAll', COLLECTION)],
    'ForwardingListMultimap': [('get replaceValues', '?'), ('removeAll', OBJECT)],
    'ForwardingMap': [('put', '?')],
    'ForwardingMultimap': [('get put putAll replaceValues', '?'), ('containsKey equals remove removeAll', OBJECT)],
    'ForwardingMultiset': [('add setCount', '?'), ('count equals remove', OBJECT)],
    'ForwardingSetMultimap': [('get replaceValues', '?'), ('removeAll', OBJECT)],
    'ForwardingTable': [('containsValue equals', OBJECT)],
    'ImmutableRangeMap': [('subRangeMap', RANGE)],
    'ImmutableRangeSet': [('intersects subRangeSet', RANGE), ('unionOf', ITERABLE)],
    'Iterables': [('frequency', OBJECT)],
    'Lists': [('newCopyOnWriteArrayList', ITERABLE)],
    'Maps': [('difference', MAP), ('difference', JU + 'SortedMap'), ('filterEntries', 'com.google.common.base.Predicate')],
    'Multimaps': [('flatteningToMultimap', JU + 'function.Function'), ('invertFrom', MULTIMAP),
                  ('newSortedSetMultimap', 'com.google.common.base.Supplier')],
    'Multisets': [('copyHighestCountFirst', MULTISET)],
    'Ordering': [('immutableSortedCopy', ITERABLE)],
    'Range': [('encloseAll', ITERABLE), ('intersection span', RANGE)],
    'Sets': [('newCopyOnWriteArraySet', ITERABLE), ('symmetricDifference', SET)],
    'TreeTraverser': [('children', '?')],
}
# results that are not views: a new collection, or one that is detached from the object; it shares the elements
DETACHED = {**{t: 'removeAll replaceValues' for t in ('Multimap', 'ListMultimap', 'SetMultimap', 'ForwardingMultimap',
                                                      'ForwardingListMultimap', 'ForwardingSetMultimap')},
            'TreeRangeMap': 'getEntry'}
# arguments that are copied: the object keeps the elements only
COPIED = {
    **{t: [('replaceValues', ITERABLE)] for t in ('Multimap', 'SetMultimap', 'ForwardingMultimap',
                                                 'ForwardingSetMultimap')},
    'ForwardingList': [('addAll', COLLECTION)], 'ForwardingMap': [('putAll', MAP)],
    'ForwardingTable': [('putAll', PKG + '.Table')], 'MutableClassToInstanceMap': [('putAll', MAP)],
    'Table': [('putAll', PKG + '.Table')],
}
# ForwardingBlockingDeque, after the JDK's BlockingDeque: nothing in the corpus implements its delegate()
BLOCKING_TAKE = 'poll pollFirst pollLast take takeFirst takeLast'
BLOCKING_PUT = 'offer offerFirst offerLast put putFirst putLast'


def type_rows():
    for c, (expected, gap) in TYPES.items():
        yield f'{PKG}.{c}', expected, 'T: ' + gap


def argument_rows():
    for c, entries in READ_ARGUMENTS.items():
        for names, pt in entries:
            for name in names.split():
                yield f'{PKG}.{c}#{name}({pt})', '@NotModified', 'M4: the argument is read'
    for c, entries in COPIED.items():
        for name, pt in entries:
            yield f'{PKG}.{c}#{name}({pt})', '@NotModified @Independent(hc = true)', 'V5: the argument is copied'
    for c, names in DETACHED.items():
        for name in names.split():
            yield f'{PKG}.{c}#{name}', '@Independent(hc = true)', 'V5: the result is not a view'
    deque = PKG + '.ForwardingBlockingDeque#'
    for name in BLOCKING_TAKE.split():
        yield deque + name, '@Modified @Independent(hc = true)', 'M1: a mutator'
    for name in BLOCKING_PUT.split():
        yield deque + name, '@Modified', 'M1: a mutator'
        yield f'{deque}{name}(?)', '@NotModified @Independent(hc = true)', 'V5: the element is kept'
    yield deque + 'drainTo', '@Modified', 'M1: a mutator'
    yield f'{deque}drainTo({COLLECTION})', '@Modified @Independent(hc = true)', 'V5: it receives the elements'


def view_rows():
    for c, entries in STATIC_VIEWS.items():
        for names, parameter_types in entries:
            for name in names.split():
                for pt in parameter_types:
                    yield (f'{PKG}.{c}#{name}({pt})', '@NotModified @Independent(dependentReturnValue = true)',
                           'V1: the result is a view of the argument')
    yield (f'{PKG}.Iterables#consumingIterable({JL}Iterable)', '@Modified', 'V3: iterating removes the elements')
    for c, names in INSTANCE_VIEWS.items():
        for name in names.split():
            yield f'{PKG}.{c}#{name}', '@NotModified @Dependent', 'V2: the result is a view of the object'
    for c, (name, exceptions) in OWN_ITERATORS.items():
        yield (f'{PKG}.{c}#{name}', f'@NotModified @Independent(hc = true, {exceptions})',
               'V4: an iterator over the object')
    for name in FLUENT_READS.split():
        yield f'{PKG}.FluentIterable#{name}', '@NotModified', 'M2: a pure query'
    for name, parameter_types in COMPARISONS.items():
        for suffix in [''] + [f'({pt})' for pt in parameter_types]:
            yield f'{PKG}.Ordering#{name}{suffix}', '@NotModified', 'M3: a comparison reads'
    for c, names in READS.items():
        for name in names.split():
            yield f'{PKG}.{c}#{name}', '@NotModified', 'M2: a pure query'
    yield from argument_rows()
    yield from type_rows()


def print_view_rows():
    print('\n### Views: stated, not computed\n')
    print('| pattern | computed | expected | gap |')
    print('|---|---|---|---|')
    for pattern, expected, gap in view_rows():
        print(f'| `{pattern}` | not compared | {expected} | {gap} |')


def load(d):
    """Types by dotted FQN; a nested type is an 'S' node (`SBuilder(0)`) among its owner's subs."""
    types = {}

    def walk(n, outer):
        if 'name' not in n:  # the file's format header, {"format": "maddi-analysis-results", ...}
            return
        kind = n['name'][0]
        if kind == 'T':
            name = n['name'][1:]
        elif kind == 'S' and outer:
            name = outer + '.' + n['name'][1:].split('(')[0]
        else:
            return
        types[name] = n
        for s in n.get('subs', []):
            walk(s, name)
        if isinstance(n.get('sub'), dict):
            walk(n['sub'], name)

    for f in glob.glob(d + '/*.json'):
        for n in json.load(open(f)):
            walk(n, '')
    return types


def members(n):
    return n.get('subs', []) + ([n['sub']] if isinstance(n.get('sub'), dict) else [])


def computed(n):
    d = n.get('data', {})
    level = d.get('immutableType', 0)
    parts = [IMM[level]]
    if d.get('eventuallyImmutableType'):
        parts[0] += ' (eventual)'
    if level < 2:
        ind = d.get('independentType', 0)
        conditional = isinstance(ind, list)
        parts.append(IND.get(ind[0] if conditional else ind, '@Dependent') + (' (conditional)' if conditional else ''))
        if d.get('containerType') == 1:
            parts.append('@Container')
    return ' '.join(parts)


def summarise(types, matched):
    c = Counter(computed(types[t]) for t in matched)
    if len(c) == 1:
        (v, n), = c.items()
        return f'{v} ({n})'
    return ', '.join(f'{v} ({n})' for v, n in c.most_common())


def public_types(source_dir):
    """The public types declared in the package's source directory: top-level, and nested one level down."""
    decl = re.compile(r'^(\s*)((?:(?:public|protected|private|static|final|abstract|sealed|non-sealed)\s+)*)'
                      r'(class|interface|enum|@interface|record)\s+(\w+)')
    result = set()
    for f in sorted(glob.glob(os.path.join(source_dir, '*.java'))):
        top = os.path.basename(f)[:-5]
        top_is_interface = False
        for line in open(f):
            m = decl.match(line)
            if not m:
                continue
            indent, modifiers, kind, name = m.groups()
            if indent == '':
                top_is_interface = kind in ('interface', '@interface')
                if 'public' in modifiers:
                    result.add(PKG + '.' + name)
            elif name != top and ('public' in modifiers or top_is_interface and 'private' not in modifiers):
                # a member type of an interface is implicitly public (Multiset.Entry, Table.Cell)
                result.add(PKG + '.' + top + '.' + name)
    return result


def rows_in_order(types, public=None):
    scope = sorted(t for t in types if t.startswith(PKG + '.') and not t.endswith('package-info')
                   and (public is None or t in public))
    top = [t for t in scope if '.' not in t[len(PKG) + 1:]]
    names = {t.rsplit('.', 1)[1] for t in top}
    rows = []
    # nested builders first: a mutable container that becomes an immutable collection
    for t in scope:
        if t.endswith('.Builder') and t.rsplit('.', 2)[1].startswith('Immutable'):
            rows.append((t, MUTABLE_CONTAINER, 'a builder: mutable, stores its arguments, never modifies them'))
    for n in sorted(names):
        fqn = PKG + '.' + n
        if n in UTILITIES:
            rows.append((fqn, UTILITY, 'static methods only'))
        elif n in VALUES:
            rows.append((fqn, VALUE, 'a value'))
        elif n.startswith('Immutable'):
            rows.append((fqn + '*', HC_CONTAINER,
                         'G1: the abstract class is implemented by package-private classes sharing code with the mutable ones'))
        elif n in MUTABLE:
            rows.append((fqn, MUTABLE_CONTAINER, 'a mutable collection stores its arguments, never modifies them'))
        elif n in INTERFACES:
            rows.append((fqn, MUTABLE_CONTAINER, 'a collection contract with mutators, shared by mutable and immutable implementations'))
    return rows, scope


def matches(pattern, fqn):
    return fqn.startswith(pattern[:-1]) if pattern.endswith('*') else pattern == fqn


def main():
    if sys.argv[1:] == ['--views']:
        return print_view_rows()
    types = load(sys.argv[1])
    public = public_types(sys.argv[2]) if len(sys.argv) > 2 else None
    rows, scope = rows_in_order(types, public)
    print('| pattern | computed | expected | gap |')
    print('|---|---|---|---|')
    claimed = set()
    for pattern, expected, gap in rows:
        matched = [t for t in scope if t not in claimed and matches(pattern, t)]
        claimed.update(matched)
        if not matched:
            continue
        print(f'| `{pattern}` | {summarise(types, matched)} | {expected} | {gap} |')
    member_rows = []
    for t in scope:
        s = t[len(PKG) + 1:].split('.')[0]
        if s.startswith('Immutable') and not t.endswith('.Builder') or s in UTILITIES or s in VALUES:
            continue
        for m in members(types[t]):
            if m['name'][0] != 'M':
                continue
            name = m['name'][1:].split('(')[0]
            nonmod = m.get('data', {}).get('nonModifyingMethod') == 1
            if name in MUTATORS and nonmod and (s in MUTABLE or s in INTERFACES or t.endswith('.Builder')):
                member_rows.append((t, name, '@NotModified', '@Modified', 'M1: a mutator'))
            elif not nonmod and (name in QUERIES and 'Iterator' not in s or name in ITERATOR_QUERIES):
                member_rows.append((t, name, '@Modified', '@NotModified', 'M2: a pure query'))
    seen = set()
    for t, name, comp, exp, gap in sorted(member_rows):
        if (t, name) in seen:
            continue
        seen.add((t, name))
        print(f'| `{t}#{name}` | {comp} | {exp} | {gap} |')
    print_view_rows()
    print(f'\n<!-- {len(claimed)} of {len(scope)} types in scope carry an expected row; '
          f'{len(seen)} member rows -->', file=sys.stderr)


if __name__ == '__main__':
    main()
