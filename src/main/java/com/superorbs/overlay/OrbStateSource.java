package com.superorbs.overlay;

import com.superorbs.model.Orb;
import com.superorbs.render.OrbState;
import java.util.Optional;

/** Supplies the current look of an orb; empty means nothing to draw yet (the slot is kept). */
public interface OrbStateSource
{
	Optional<OrbState> state(Orb o, long nowMs);
}
