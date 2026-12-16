package com.superorbs.model;

/**
 * Where the quick prayer preview shows (owner, 2026-12-12). Opposite and With other tooltips are Quick Prayer
 * Preview's own two choices (Enriath / Hydrox6); In the hover box puts the icons in this plugin's prayer box instead.
 */
public enum QuickPreviewPlace
{
	OPPOSITE("Opposite"), WITH_OTHERS("With other tooltips"), IN_HOVER_BOX("In the hover box");

	private final String label;

	QuickPreviewPlace(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
