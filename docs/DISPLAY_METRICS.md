# MFA and MFD display resolution, fonts and measurements

Reference as of 2026-10-28 — **2018 Golf 7 facelift, monochrome MQB cluster,
5G1 920 740 C, software 0310, hardware 202**. Pixel measurements for this unit
are still pending.

## Research findings

The available sources did not establish the panel resolution, usable text area and
font metrics for monochrome and color MQB and PQ clusters. Search engines, Volkswagen
Newsroom, replacement display suppliers and self-study program sites returned HTTP 403
on the research network. GitHub was accessible, but searching for the specific part
number there yielded no usable font or resolution data. Other documentation may exist.

| Variant | Status of verified pixel measurements for AAtoKombi |
| --- | --- |
| Monochrome MQB, 5G1 920 740 C / SW 0310 / HW 202 | Pending. Can be measured manually. |
| Other monochrome MQB | Pending. Verify each unit before reusing the reference measurements. |
| Color MQB | Pending. Needs its own font and layout measurements. |
| Monochrome PQ | Pending. Generation and part number are required. |
| Color PQ | Pending. Generation and part number are required. |
| AID / Virtual Cockpit | Pending for BAP text rows. Video dimensions do not establish text metrics. |

The following open-source projects cover older or different display paths.

- [MFAImageTool](https://github.com/surdu/MFAImageTool/blob/master/index.html) uses a
  **64 × 88 pixel drawing area** with the older VW2002FISWriter interface. This gives
  neither the full resolution of a current cluster nor the width of an MQB text row.
- [TLBFISLib](https://github.com/domnulvlad/TLBFISLib) documents the older three-wire
  interface and several text fonts. Its font selection does not establish which fonts
  the Golf 7 cluster uses for BAP text.
- [VcMOSTRenderMqb](https://github.com/OneB1t/VcMOSTRenderMqb) sends video to the
  Virtual Cockpit over MOST. A font used in that video does not describe the
  `CurrentStationInfo` or `TurnToInfo` rows that the cluster renders.

None of these sources supplied a pixel profile for this test branch.

## Evidence from the supplied HMI

The `MIBHMI.jar` generated from the supplied JXE contains no TTF, OTF, FNT, BDF or PCF
font files. Other formats could still contain embedded fonts. For AAtoKombi, the BAP
functions send text to the instrument cluster, which draws the rows using its own fonts.

The audio and navigation versions of `ASG_Capabilities_PresentationCapabilities` inspected
here contain no character width table or pixel widths for these rows. The inspected
`DisplayIdentification` and `KombiDisplayStatus` classes also lack these metrics.

The serializer constructors and the methods `BAPString.computeMaximalStringPayloadByteLength`
and `transformContentByByteLength` establish the following **transport limits**.

| Field | BAPString capacity | UTF-8 payload after the length prefix |
| --- | ---: | ---: |
| MQB media, per field | 73 bytes | 72 bytes |
| PQ media, per field | 49 bytes | 48 bytes |
| MQB navigation `turnToInfo` | 76 bytes | 75 bytes |
| PQ navigation `turnToInfo` | 75 bytes | 74 bytes |

These limits do not determine the number of visible pixels or characters. The media
limits of 72 and 48 bytes equal the character count only for single-byte ASCII text.

## Measuring the monochrome MQB reference cluster

Measured widths would improve the current character-count estimates. A width table
is sufficient to detect clipping. Full glyph bitmaps and the official font name
are optional.

Measure each layout separately.

| View | Row to measure |
| --- | --- |
| Media with progress off | Track title in the large primary row |
| Media with progress on | Track title, plus artist, album and progress rows to verify the layout |
| Navigation on the Media page | Street name in the secondary row with lane guidance hidden |
| Native Navigation page via BAP | Street name, if available on the unit |

Mark unavailable layouts as such. Combine two rows only after verifying that identical
test strings produce identical measurements.

1. Measure the **usable row width in physical LCD pixels** between clipping boundaries.
   Exclude margins, icons and reserved areas. Panel diagonal alone is insufficient.
2. Measure the **character advance** from the start of one character to the start of the
   next, including spacing. The illuminated pixels cover only part of that distance.
3. Include **spaces, digits, punctuation, upper- and lowercase letters**, the accented
   characters and sharp S in `ÄÖÜäöüß`. A good initial comparison uses `i`, `l`, `I`, `M`, `W`,
   `m`, `w` and `0`.
4. Try **strings close to the clipping boundary**. Record which character is partly or
   completely clipped to account for centering and possible ellipses.

Repetitions such as `iiiiiiiiii`, `MMMMMMMMMM`, `0000000000` and `A A A A` help measure
advance. For ten identical characters without kerning, use the following formula.

`advance = (width of ten characters in pixels − width of one character in pixels) / 9`

Compare the widths of `AV`, `VA`, `To` and `WA` with the sum of their individual advances.
Differences may indicate kerning, which limits the accuracy of single-character width
tables. When measuring photos, count actual LCD pixels and account for camera scaling.

### Minimum measurement record

| Field | Value to record |
| --- | --- |
| Part number / hardware / software | For example, 5G1 920 740 C / 202 / 0310 |
| View and row | Layout and line being measured |
| Progress | On or off |
| Usable row width | Physical LCD pixels |
| Character or test string | Exact text sent |
| Illuminated area | Width in pixels |
| Advance | Include spacing |
| Clipping | Characters partly or fully clipped |

The measurements would support a custom pixel profile. This branch still uses estimates
because measured values are unavailable. A profile would improve decisions about **when**
and **how far** to scroll. BAP still sends text and cannot position individual pixels for
smooth animation.
