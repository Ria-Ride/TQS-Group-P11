/** The passengers on the benches: where they sit, and the colours of their skin and clothes. */
const PASSENGERS = [
  { x: 502, skin: "#C68A5E", clothes: "#FFFFFF" },
  { x: 540, skin: "#F0C3A0", clothes: "#F4C04E" },
  { x: 578, skin: "#8D5A3B", clothes: "#0E4F63" },
  { x: 616, skin: "#F0C3A0", clothes: "#FFFFFF" },
  { x: 654, skin: "#C68A5E", clothes: "#D8571E" },
  { x: 692, skin: "#E5AE86", clothes: "#0E4F63" },
  { x: 730, skin: "#8D5A3B", clothes: "#F4C04E" },
];

const HULL =
  "M352 470 C346 540 392 606 474 612 H742 C838 608 890 540 884 412 C882 396 862 392 856 408 C850 498 806 552 734 556 H478 C420 552 388 520 378 470 C374 456 354 456 352 470 Z";

/** A moliceiro as they sail the canals today: no mast, benches of passengers, painted ends. */
function Moliceiro() {
  return (
    <g>
      <defs>
        <clipPath id="riaride-hull">
          <path d={HULL} />
        </clipPath>
      </defs>
      {PASSENGERS.map(({ x, skin, clothes }) => (
        <g key={x}>
          <path d={`M${x - 15} 570 V540 a15 15 0 0 1 30 0 V570 Z`} fill={clothes} />
          <circle cx={x} cy="513" r="11" fill={skin} />
        </g>
      ))}
      {/* The skipper stands at the stern. */}
      <path d="M430 560 V502 a14 14 0 0 1 28 0 V560 Z" fill="#12333E" />
      <circle cx="444" cy="474" r="11" fill="#E5AE86" />
      <path d="M431 470 a13 11 0 0 1 26 0 h8 v4 h-34 Z" fill="#FFFFFF" />
      <path d={HULL} fill="#0A3644" />
      <g clipPath="url(#riaride-hull)">
        <path d="M770 520 L840 620 H920 V380 H830 Z" fill="#D8571E" />
        <path d="M758 520 L828 620 H846 L776 520 Z" fill="#FFFFFF" />
        <path d="M452 520 L382 620 H320 V440 H400 Z" fill="#D8571E" />
        <path d="M462 520 L392 620 H374 L444 520 Z" fill="#FFFFFF" />
      </g>
      <path d="M462 580 H760" stroke="#F4C04E" strokeWidth="9" strokeLinecap="round" />
    </g>
  );
}

/**
 * The lagoon of the brand, in the flat shapes and colours of the logo: salt heaps on the far bank,
 * a moliceiro and the two waves. Decoration only. `wide` is the low banner of the home page: the
 * boat goes to the right, which leaves the sky on the left for the greeting.
 */
export function LagoonScene({ wide = false }: { wide?: boolean }) {
  return (
    <svg
      className="lagoon"
      viewBox={wide ? "0 290 1200 390" : "0 0 1200 800"}
      preserveAspectRatio={wide ? "xMaxYMax slice" : "xMidYMax slice"}
      aria-hidden="true"
      focusable="false"
    >
      <rect width="1200" height="800" fill="#D3EBF0" />
      {!wide && <circle className="lagoon-sun" cx="790" cy="250" r="62" fill="#FFFFFF" />}
      <path d="M0 452 H1200 V520 H0 Z" fill="#5E9FAE" />
      <g transform={wide ? "translate(440 0)" : "translate(340 0)"}>
        <path d="M96 454 L152 384 Q160 376 168 384 L224 454 Z" fill="#FFFFFF" />
        <path d="M206 454 L250 402 Q257 395 264 402 L308 454 Z" fill="#FFFFFF" />
        <path d="M164 381 Q168 382 170 386 L224 454 H178 Z" fill="#B9DCE4" />
        <path d="M261 400 Q264 401 266 405 L308 454 H270 Z" fill="#B9DCE4" />
      </g>
      <path d="M0 470 H1200 V800 H0 Z" fill="#7FC8D6" />
      {/* The low walls of the salt pans */}
      <path
        d="M0 492 H1200 M0 524 H1200 M120 470 L40 524 M330 470 L285 524 M540 470 L530 524 M750 470 L775 524 M960 470 L1020 524"
        stroke="#A9DBE5"
        strokeWidth="5"
        fill="none"
      />
      {/*
       * The inner group puts the stern at x = 0, so the sailing animation (theme.css) moves the
       * boat in scene units whatever its size. The outer transform attribute is where the boat
       * rests when the animation is off (reduced motion): a running CSS animation overrides it.
       */}
      <g className="lagoon-boat" transform={wide ? "translate(760 0)" : "translate(352 0)"}>
        <g transform={wide ? "translate(-275 112) scale(0.78)" : "translate(-352 0)"}>
          <Moliceiro />
        </g>
      </g>
      {/* The two waves of the logo */}
      <path
        d="M0 632 C190 566 372 578 560 622 C770 672 980 650 1200 592 V800 H0 Z"
        fill="#D8571E"
      />
      <path
        d="M0 690 C210 606 430 592 620 640 C820 690 1010 682 1200 622 V800 H0 Z"
        fill="#0E4F63"
      />
    </svg>
  );
}
