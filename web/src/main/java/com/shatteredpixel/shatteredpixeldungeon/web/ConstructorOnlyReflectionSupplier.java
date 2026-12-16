package com.shatteredpixel.shatteredpixeldungeon.web;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.teavm.classlib.ReflectionContext;
import org.teavm.classlib.ReflectionSupplier;
import org.teavm.model.ClassReader;
import org.teavm.model.FieldReader;
import org.teavm.model.MethodDescriptor;
import org.teavm.model.MethodReader;
import org.teavm.model.ValueType;

public class ConstructorOnlyReflectionSupplier implements ReflectionSupplier {

	private static final MethodDescriptor NO_ARG_INIT = new MethodDescriptor("<init>", ValueType.VOID);

	private static final Set<String> ALLOWED_CLASSES = new HashSet<>();
	private static final Set<String> FULL_REFLECTION_CLASSES = new HashSet<>();

	public static void reset() {
		ALLOWED_CLASSES.clear();
		FULL_REFLECTION_CLASSES.clear();
	}

	public static void addConstructorClass(String className) {
		ALLOWED_CLASSES.add(className);
	}

	public static void addFullReflectionClass(String className) {
		ALLOWED_CLASSES.add(className);
		FULL_REFLECTION_CLASSES.add(className);
	}

	@Override
	public Collection<String> getAccessibleFields(ReflectionContext context, String className) {
		if (!FULL_REFLECTION_CLASSES.contains(className)) {
			return Collections.emptyList();
		}
		ClassReader cls = context.getClassSource().get(className);
		if (cls == null) {
			return Collections.emptyList();
		}
		HashSet<String> fields = new HashSet<>();
		for (FieldReader field : cls.getFields()) {
			fields.add(field.getName());
		}
		return fields;
	}

	@Override
	public Collection<MethodDescriptor> getAccessibleMethods(ReflectionContext context, String className) {
		if (!ALLOWED_CLASSES.contains(className)) {
			return Collections.emptyList();
		}
		ClassReader cls = context.getClassSource().get(className);
		if (cls == null) {
			return Collections.emptyList();
		}
		if (FULL_REFLECTION_CLASSES.contains(className)) {
			HashSet<MethodDescriptor> methods = new HashSet<>();
			for (MethodReader method : cls.getMethods()) {
				methods.add(method.getDescriptor());
			}
			return methods;
		}
		if (cls.getMethod(NO_ARG_INIT) != null) {
			return Collections.singleton(NO_ARG_INIT);
		}
		return Collections.emptyList();
	}

	@Override
	public boolean isClassFoundByName(ReflectionContext context, String name) {
		return ALLOWED_CLASSES.contains(name);
	}
}
