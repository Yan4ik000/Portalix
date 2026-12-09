package dev.portalix.compat.java;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Supplier;

public final class ScopedValue<T> {
  private final ThreadLocal<T> current = new ThreadLocal<>();

  private ScopedValue() {}

  public static <T> ScopedValue<T> newInstance() {
    return new ScopedValue<>();
  }

  public static <T> Binding<T> where(ScopedValue<T> scope, T value) {
    return new Binding<>(scope, Objects.requireNonNull(value));
  }

  public boolean isBound() {
    return current.get() != null;
  }

  public T get() {
    T value = current.get();
    if (value == null) throw new NoSuchElementException();
    return value;
  }

  public T orElse(T fallback) {
    T value = current.get();
    return value != null ? value : fallback;
  }

  public static final class Binding<T> {
    private final ScopedValue<T> scope;
    private final T value;

    private Binding(ScopedValue<T> scope, T value) {
      this.scope = scope;
      this.value = value;
    }

    public void run(Runnable action) {
      call(() -> {
        action.run();
        return null;
      });
    }

    public <R> R call(Supplier<R> action) {
      T previous = scope.current.get();
      scope.current.set(value);
      try {
        return action.get();
      } finally {
        if (previous == null) scope.current.remove();
        else scope.current.set(previous);
      }
    }
  }
}
