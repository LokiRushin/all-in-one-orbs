package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.Test;

public class OrbStateTest
{
	private static List<Field> stateFields()
	{
		List<Field> out = new ArrayList<>();
		for (Field f : OrbState.class.getDeclaredFields())
		{
			if (!Modifier.isStatic(f.getModifiers()))
			{
				out.add(f);
			}
		}
		return out;
	}

	/** A value unlike the builder's default for each field type. */
	private static Object odd(Class<?> t, int i, Object byDefault)
	{
		if (t == int.class)
		{
			return 1 + i;
		}
		if (t == double.class)
		{
			return 0.125 + i / 1000.0;
		}
		if (t == boolean.class)
		{
			return !(Boolean) byDefault;
		}
		if (t == String.class)
		{
			return "s" + i;
		}
		if (t == Color.class)
		{
			return new Color(i * 7 % 256, 3, 200);
		}
		if (t == OptionalDouble.class)
		{
			return OptionalDouble.of(0.3 + i / 1000.0);
		}
		if (t == java.awt.image.BufferedImage.class)
		{
			return new java.awt.image.BufferedImage(1 + i, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		}
		if (t == ClassicOrbArt.class)
		{
			java.awt.image.BufferedImage sprite = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			return new ClassicOrbArt(sprite, sprite, sprite, sprite);
		}
		if (t == CompassWedges.class)
		{
			return new CompassWedges(i % 4, true, true, false, 0.1 * i, true, Color.WHITE, Color.WHITE, Color.RED,
				Color.BLACK, Color.RED, true);
		}
		if (t == double[].class)
		{
			return new double[] {0.2 + i / 1000.0};
		}
		if (t == java.util.Map.class)
		{
			return java.util.Map.of(com.superorbs.model.Orb.RUN, "text" + i);
		}
		if (t.isEnum())
		{
			Object[] values = t.getEnumConstants();
			return values[values.length - 1];
		}
		throw new AssertionError("add a test value for " + t);
	}

	/** toBuilder must carry every field, including ones added later (it replaced a hand-kept copy list). */
	@Test
	public void toBuilderCarriesEveryField() throws Exception
	{
		OrbState.Builder b = OrbState.builder();
		Class<?> bc = OrbState.Builder.class;
		List<Field> fields = stateFields();
		int i = 0;
		for (Field f : fields)
		{
			Field bf = bc.getDeclaredField(f.getName());
			bf.setAccessible(true);
			Object v = odd(f.getType(), i++, bf.get(OrbState.builder()));
			assertNotEquals(f.getName() + " test value must differ from the default", bf.get(OrbState.builder()), v);
			bf.set(b, v);
		}
		OrbState original = b.build();
		OrbState copy = original.toBuilder().build();
		for (Field f : fields)
		{
			assertEquals(f.getName(), f.get(original), f.get(copy));
		}
		assertEquals("builder and state have the same fields", fields.size(), countInstanceFields(bc));
	}

	private static int countInstanceFields(Class<?> c)
	{
		int n = 0;
		for (Field f : c.getDeclaredFields())
		{
			if (!Modifier.isStatic(f.getModifiers()))
			{
				n++;
			}
		}
		return n;
	}
}
