// What JUnit's tests need beside xUnit's Assert: the compatibility source of the junit:xunit mapping.
#nullable enable
using System;
using Xunit;
using Xunit.Sdk;

// JUnit runs test classes one after another, and their code may count on it
[assembly: CollectionBehavior(DisableTestParallelization = true)]

namespace Maddi.JavaCompat;

/// <summary>org.opentest4j.AssertionFailedError: the failure of an assertion, which a test may extend.</summary>
public class JavaAssertionFailedError : XunitException
{
    public JavaAssertionFailedError() : base("") { }

    public JavaAssertionFailedError(string? message) : base(message) { }

    public JavaAssertionFailedError(string? message, Exception? cause) : base(message, cause) { }
}

/// <summary>JUnit's assertions with a message, or without a counterpart in xUnit's Assert.</summary>
public static class JavaAssertions
{
    public static void True(bool condition, Func<string> message) { if (!condition) Assert.Fail(message()); }

    public static void False(bool condition, Func<string> message) { if (condition) Assert.Fail(message()); }

    public static void Equal<T>(T expected, T actual, string? message) =>
        WithMessage(() => Assert.Equal(expected, actual), () => message);

    public static void Equal<T>(T expected, T actual, Func<string> message) =>
        WithMessage(() => Assert.Equal(expected, actual), message);

    public static void Null(object? actual, string? message) => WithMessage(() => Assert.Null(actual), () => message);

    public static void Null(object? actual, Func<string> message) => WithMessage(() => Assert.Null(actual), message);

    public static void NotNull(object? actual, string? message) => WithMessage(() => Assert.NotNull(actual), () => message);

    public static void NotNull(object? actual, Func<string> message) => WithMessage(() => Assert.NotNull(actual), message);

    public static T Throws<T>(Action code) where T : Exception => Assert.ThrowsAny<T>(code);

    public static void DoesNotThrow(Action code)
    {
        try
        {
            code();
        }
        catch (Exception e)
        {
            throw new JavaAssertionFailedError("Unexpected exception thrown: " + e, e);
        }
    }

    public static T DoesNotThrow<T>(Func<T> code)
    {
        T result = default!;
        DoesNotThrow(() => { result = code(); });
        return result;
    }

    private static void WithMessage(Action assertion, Func<string?> message)
    {
        try
        {
            assertion();
        }
        catch (XunitException e)
        {
            throw new JavaAssertionFailedError(message() + " ==> " + e.Message, e);
        }
    }
}
