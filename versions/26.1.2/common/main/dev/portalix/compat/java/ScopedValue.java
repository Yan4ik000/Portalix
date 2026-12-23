package dev.portalix.compat.java;

import java.util.function.Supplier;

public final class ScopedValue<T> {
  private final java.lang.ScopedValue<T> value = java.lang.ScopedValue.newInstance();

  private ScopedValue() {}

  public static <T> ScopedValue<T> newInstance() {
    return new ScopedValue<>();
  }

  public static <T> Binding<T> where(ScopedValue<T> scope, T value) {
    return new Binding<>(java.lang.ScopedValue.where(scope.value, value));
  }

  public boolean isBound() {
    return value.isBound();
  }

  public T get() {
    return value.get();
  }

  public T orElse(T fallback) {
    return value.isBound() ? value.get() : fallback;
  }

  public static final class Binding<T> {
    private final java.lang.ScopedValue.Carrier carrier;

    private Binding(java.lang.ScopedValue.Carrier carrier) {
      this.carrier = carrier;
    }

    public void run(Runnable action) {
      carrier.run(action);
    }

    public <R> R call(Supplier<R> action) {
      return carrier.call(action::get);
    }
  }
}
