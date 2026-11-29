/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.widget.TextView;

import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

/** The picture at the top of VoLTE (experimental), with whether 4G calling is allowed. */
public class VolteHeroPreference extends Preference {

    private boolean mOn;

    public VolteHeroPreference(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.volte_hero);
        setSelectable(false);
        setPersistent(false);
    }

    void setOn(boolean on) {
        if (on != mOn) {
            mOn = on;
            notifyChanged();
        }
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        final Context c = getContext();
        final GradientDrawable card = new GradientDrawable();
        card.setCornerRadius(ExynosStyle.dp(c, Ver.SEVENTEEN ? 36 : 32));
        card.setColor(ExynosStyle.surfaceContainerHighest(c));
        holder.findViewById(R.id.volte_card).setBackground(card);
        ((VolteArt) holder.findViewById(R.id.volte_art)).setOn(mOn);
        final TextView title = (TextView) holder.findViewById(R.id.volte_hero_title);
        title.setText(mOn ? R.string.volte_hero_on : R.string.volte_hero_off);
        title.setTextColor(ExynosStyle.onSurface(c));
        final TextView sub = (TextView) holder.findViewById(R.id.volte_hero_summary);
        sub.setText(mOn ? R.string.volte_hero_on_summary : R.string.volte_hero_off_summary);
        sub.setTextColor(ExynosStyle.onSurfaceVariant(c));
        holder.itemView.setContentDescription(title.getText() + ". " + sub.getText());
    }
}
