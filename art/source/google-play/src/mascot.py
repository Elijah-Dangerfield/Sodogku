"""Sodogku mascot as layered SVG, traced from the in-app dog. Local box is 1260 x 1020, face centred on x=609."""

DEFS = '''
<radialGradient id="dgHead" gradientUnits="userSpaceOnUse" cx="560" cy="350" r="560"><stop offset="0" stop-color="#ffffff"/><stop offset=".5" stop-color="#f6f4f0"/><stop offset=".78" stop-color="#e6e0d8"/><stop offset="1" stop-color="#c9beb0"/></radialGradient>
<linearGradient id="dgChin" gradientUnits="userSpaceOnUse" x1="0" y1="690" x2="0" y2="890"><stop offset="0" stop-color="#a4917d" stop-opacity="0"/><stop offset=".55" stop-color="#a4917d" stop-opacity=".28"/><stop offset="1" stop-color="#93806c" stop-opacity=".75"/></linearGradient>
<linearGradient id="dgSide" gradientUnits="userSpaceOnUse" x1="250" y1="0" x2="968" y2="0"><stop offset="0" stop-color="#a89a88" stop-opacity=".45"/><stop offset=".2" stop-color="#a89a88" stop-opacity="0"/><stop offset=".8" stop-color="#a89a88" stop-opacity="0"/><stop offset="1" stop-color="#a89a88" stop-opacity=".6"/></linearGradient>
<radialGradient id="dgEarL" gradientUnits="userSpaceOnUse" cx="295" cy="365" r="350"><stop offset="0" stop-color="#e3a653"/><stop offset=".38" stop-color="#cc8429"/><stop offset=".75" stop-color="#a86415"/><stop offset="1" stop-color="#8a4d0b"/></radialGradient>
<radialGradient id="dgEarR" gradientUnits="userSpaceOnUse" cx="930" cy="355" r="350"><stop offset="0" stop-color="#e3a653"/><stop offset=".38" stop-color="#cc8429"/><stop offset=".75" stop-color="#a86415"/><stop offset="1" stop-color="#8a4d0b"/></radialGradient>
<radialGradient id="dgPatch" gradientUnits="userSpaceOnUse" cx="725" cy="445" r="260"><stop offset="0" stop-color="#d89640"/><stop offset=".5" stop-color="#cb8226"/><stop offset="1" stop-color="#b87018"/></radialGradient>
<radialGradient id="dgFade" gradientUnits="userSpaceOnUse" cx="655" cy="655" r="135"><stop offset="0" stop-color="#ece7e0" stop-opacity=".95"/><stop offset=".45" stop-color="#e6dccd" stop-opacity=".6"/><stop offset="1" stop-color="#e6dccd" stop-opacity="0"/></radialGradient>
<radialGradient id="dgNose" gradientUnits="userSpaceOnUse" cx="585" cy="628" r="120"><stop offset="0" stop-color="#4a474c"/><stop offset=".45" stop-color="#1f1d21"/><stop offset="1" stop-color="#08080a"/></radialGradient>
<linearGradient id="dgTongue" gradientUnits="userSpaceOnUse" x1="0" y1="735" x2="0" y2="848"><stop offset="0" stop-color="#e0708d"/><stop offset=".4" stop-color="#f58fab"/><stop offset="1" stop-color="#df5f83"/></linearGradient>
<radialGradient id="dgShade"><stop offset="0" stop-color="#5b4632" stop-opacity=".34"/><stop offset="1" stop-color="#5b4632" stop-opacity="0"/></radialGradient>
<linearGradient id="dgCup" gradientUnits="userSpaceOnUse" x1="730" y1="200" x2="1090" y2="270"><stop offset="0" stop-color="#edc350"/><stop offset=".28" stop-color="#fde491"/><stop offset=".7" stop-color="#e8b63b"/><stop offset="1" stop-color="#c99626"/></linearGradient>
<clipPath id="dgHeadClip"><path d="M609 246C520 246 420 290 362 368C318 428 310 470 302 520C290 590 252 680 252 745C252 850 420 889 609 889C798 889 966 850 966 745C966 680 928 590 916 520C908 470 900 428 856 368C798 290 698 246 609 246Z"/></clipPath>
'''
HEAD = 'M609 246C520 246 420 290 362 368C318 428 310 470 302 520C290 590 252 680 252 745C252 850 420 889 609 889C798 889 966 850 966 745C966 680 928 590 916 520C908 470 900 428 856 368C798 290 698 246 609 246Z'
EAR = 'M440 296C405 276 370 270 335 276C225 296 158 420 158 530C158 625 200 690 268 716C310 640 330 420 440 296Z'

def eye(cx, look, blink):
    if blink:
        return f'<path d="M{cx-34} 540Q{cx} 508 {cx+34} 540" fill="none" stroke="#1b191d" stroke-width="13" stroke-linecap="round"/>'
    dx, dy = look
    return (f'<ellipse cx="{cx}" cy="534" rx="33" ry="39" fill="#141318"/>'
            f'<ellipse cx="{cx+4}" cy="548" rx="22" ry="20" fill="#3b3942" opacity=".55"/>'
            f'<circle cx="{cx-9+dx}" cy="{517+dy}" r="11" fill="#fff"/><ellipse cx="{cx+9+dx}" cy="{547+dy}" rx="5" ry="4" fill="#fff" opacity=".6"/>')

def dog(x, y, w, rot=0, tongue=True, blink=(False, False), glasses=False, cup=False, look=(0, 0), outline=0, shadow=True, name='dog'):
    """x,y = centre of the head, w = ear-to-ear width in canvas px."""
    s = w / 902
    o = [f'<g id="{name}" transform="translate({x:.1f} {y:.1f}) rotate({rot}) scale({s:.4f}) translate(-609 -568)">']
    if shadow: o.append('<ellipse cx="609" cy="850" rx="470" ry="150" fill="url(#dgShade)"/>')
    if outline:
        o.append(f'<g fill="#fff" stroke="#fff" stroke-width="{outline}" stroke-linejoin="round"><path d="{HEAD}"/><path d="{EAR}"/><path d="{EAR}" transform="translate(1218 0) scale(-1 1)"/></g>')
    if cup:
        o.append('<g id="cup"><path d="M740 178C660 160 625 215 625 270" fill="none" stroke="#c99626" stroke-width="34" stroke-linecap="round"/>'
                 '<path d="M1078 250C1165 250 1175 330 1145 385C1120 430 1085 445 1050 442" fill="none" stroke="#e8b63b" stroke-width="36" stroke-linecap="round"/>'
                 '<path d="M744 120L728 260C730 380 900 440 1030 385L1098 195Z" fill="url(#dgCup)"/>'
                 '<ellipse cx="920" cy="158" rx="181" ry="46" transform="rotate(12 920 158)" fill="#f3cd5c"/>'
                 '<ellipse cx="920" cy="158" rx="152" ry="31" transform="rotate(12 920 158)" fill="#a87d22"/></g>')
    o.append(f'<path id="ear-left" d="{EAR}" fill="url(#dgEarL)"/><path id="ear-right" d="{EAR}" transform="translate(1218 0) scale(-1 1)" fill="url(#dgEarL)"/>')
    o.append(f'<path id="head" d="{HEAD}" fill="url(#dgHead)"/>')
    o.append('<g clip-path="url(#dgHeadClip)"><path d="M240 240H980V900H240Z" fill="url(#dgSide)"/>'
             '<ellipse cx="722" cy="524" rx="132" ry="159" transform="rotate(12 722 524)" fill="#c98a3b" opacity=".18"/>'
             '<ellipse id="patch" cx="722" cy="524" rx="125" ry="152" transform="rotate(12 722 524)" fill="url(#dgPatch)"/>'
             '<circle cx="655" cy="655" r="135" fill="url(#dgFade)"/>'
             '<path d="M240 680H980V900H240Z" fill="url(#dgChin)"/>'
             '<ellipse cx="609" cy="725" rx="130" ry="70" fill="url(#dgShade)" opacity=".5"/></g>')
    o.append(f'<ellipse cx="523" cy="565" rx="60" ry="55" fill="url(#dgShade)" opacity=".6"/>')
    o.append(eye(523, look, blink[0]) + eye(703, look, blink[1]))
    if tongue:
        o.append('<path d="M545 738Q609 745 673 738Q672 785 609 785Q546 785 545 738Z" fill="#4d1522"/>'
                 '<path id="tongue" d="M567 742H652V800A42.500 45 0 0 1 567 800Z" fill="url(#dgTongue)"/><path d="M609 745V826" stroke="#cf5477" stroke-width="7" stroke-linecap="round"/>')
    else:
        o.append('<path d="M575 742Q609 750 643 742Q640 768 609 768Q578 768 575 742Z" fill="#8d2f45"/>')
    o.append('<path id="mouth" d="M505 692C528 748 585 768 609 722C633 768 690 748 713 692" fill="none" stroke="#3f322d" stroke-width="12" stroke-linecap="round" stroke-linejoin="round"/>')
    o.append('<path id="nose" d="M609 608C575 596 532 606 532 648C532 688 590 712 609 722C628 712 686 688 686 648C686 606 643 596 609 608Z" fill="url(#dgNose)"/><ellipse cx="580" cy="627" rx="13" ry="6.500" transform="rotate(-14 580 627)" fill="#fff" opacity=".85"/>')
    if glasses:
        o.append('<g id="glasses" fill="#ffffff" fill-opacity=".22" stroke="#26222a" stroke-width="13" stroke-linecap="round"><circle cx="523" cy="534" r="74"/><circle cx="703" cy="534" r="74"/><path d="M597 526Q613 512 629 526" fill="none"/><path d="M449 524L332 500M777 524L890 500" fill="none"/></g>')
    o.append('</g>')
    return ''.join(o)
